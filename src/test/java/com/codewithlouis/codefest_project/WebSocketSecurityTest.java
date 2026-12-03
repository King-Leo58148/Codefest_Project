package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.configs.WebSocketAuthChannelInterceptor;
import com.codewithlouis.codefest_project.controllers.ChatPresenceController;
import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.services.TokenBlacklistService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.Message;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.security.Principal;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebSocketSecurityTest extends ApiTestSupport {

    @Autowired private WebSocketAuthChannelInterceptor interceptor;
    @Autowired private ChatPresenceController chat;
    @Autowired private TokenBlacklistService blacklist;
    @Autowired private SimpMessagingTemplate broker;
    @LocalServerPort private int port;

    private User owner, investor, stranger;
    private Deal deal;

    @BeforeEach
    void seed() {
        owner = user("Owner", Role.OWNER);
        investor = user("Investor", Role.INVESTOR);
        stranger = user("Stranger", Role.INVESTOR);
        deal = deal(bid(pitch(owner), investor));
    }

    private Message<byte[]> frame(StompCommand command, String destination, User user, String authorization) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setSessionId("session-1");
        if (destination != null) accessor.setDestination(destination);
        if (authorization != null) accessor.setNativeHeader("Authorization", authorization);
        if (user != null) accessor.setUser(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private boolean passes(StompCommand command, String destination, User user) {
        return interceptor.preSend(frame(command, destination, user, null), null) != null;
    }

    private void assertConnectRefused(String authorization) {
        assertThrows(AccessDeniedException.class, () ->
                interceptor.preSend(frame(StompCommand.CONNECT, null, null, authorization), null));
    }

    @Test
    void connectNeedsAValidToken() {
        assertConnectRefused(null);
        assertConnectRefused("Bearer rubbish");
        String loggedOut = bearer(investor);
        blacklist.blacklist(loggedOut.substring(7));
        assertConnectRefused(loggedOut);
        String suspended = bearer(stranger);
        stranger.setSuspended(true);
        users.save(stranger);
        assertConnectRefused(suspended);
        assertNotNull(interceptor.preSend(frame(StompCommand.CONNECT, null, null, bearer(owner)), null));
    }

    @Test
    void onlyDealPartiesSubscribeToDealTopics() {
        for (String suffix : new String[]{"", "/status", "/read"}) {
            String topic = "/topic/deal/" + deal.getId() + suffix;
            assertTrue(passes(StompCommand.SUBSCRIBE, topic, owner), topic);
            assertTrue(passes(StompCommand.SUBSCRIBE, topic, investor), topic);
            assertFalse(passes(StompCommand.SUBSCRIBE, topic, stranger), topic);
            assertFalse(passes(StompCommand.SUBSCRIBE, topic, null), topic);
        }
    }

    @Test
    void onlyKnownDestinationsCanBeSubscribed() {
        assertTrue(passes(StompCommand.SUBSCRIBE, "/user/queue/notifications", stranger));
        for (String destination : new String[]{"/topic/deal/*", "/topic/**", "/topic/deal/999999",
                "/queue/notifications-userabc", "/user/queue/**"}) {
            assertFalse(passes(StompCommand.SUBSCRIBE, destination, owner), destination);
        }
    }

    @Test
    void suspendingAUserStopsNewSubscriptionsOnAnOpenSocket() {
        investor.setSuspended(true);
        users.save(investor);
        assertFalse(passes(StompCommand.SUBSCRIBE, "/topic/deal/" + deal.getId(), investor));
    }

    @Test
    void clientsCannotPublishStraightToTheBroker() {
        assertFalse(passes(StompCommand.SEND, "/topic/deal/" + deal.getId(), owner));
        assertFalse(passes(StompCommand.SEND, "/queue/notifications-userabc", owner));
        assertFalse(passes(StompCommand.SEND, "/user/" + investor.getEmail() + "/queue/notifications", owner));
        assertTrue(passes(StompCommand.SEND, "/app/chat.sendMessage/" + deal.getId(), owner));
    }

    @Test
    void strangersCannotEnterADealRoom() {
        Principal principal = () -> stranger.getEmail();
        assertThrows(AccessDeniedException.class, () -> chat.enterRoom(deal.getId(), principal));
    }

    @Test
    void overARealSocketOnlyAPartyReceivesDealMessages() throws Exception {
        BlockingQueue<String> forInvestor = listen(investor);
        BlockingQueue<String> forStranger = listen(stranger);
        Thread.sleep(500); // the simple broker sends no subscription receipt
        broker.convertAndSend("/topic/deal/" + deal.getId(), "secret terms");
        assertEquals("secret terms", forInvestor.poll(5, TimeUnit.SECONDS));
        assertNull(forStranger.poll(1, TimeUnit.SECONDS));
    }

    private BlockingQueue<String> listen(User user) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new StringMessageConverter());
        StompHeaders connect = new StompHeaders();
        connect.add("Authorization", bearer(user));
        StompSession session = client.connectAsync("ws://localhost:" + port + "/ws/websocket",
                        new WebSocketHttpHeaders(), connect, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        session.subscribe("/topic/deal/" + deal.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((String) payload);
            }
        });
        return received;
    }
}
