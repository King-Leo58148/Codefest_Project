package com.codewithlouis.codefest_project.configs;

import com.codewithlouis.codefest_project.services.ChatPresenceService;
import com.codewithlouis.codefest_project.services.DealService;
import com.codewithlouis.codefest_project.services.JwtService;
import com.codewithlouis.codefest_project.services.TokenBlacklistService;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guards the STOMP channel: a valid token is needed to connect, only known
 * destinations can be subscribed to, and clients publish only to /app.
 */
@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {

    private static final Pattern DEAL_TOPIC = Pattern.compile("/topic/deal/(\\d{1,9})(/status|/read)?");
    private static final String OWN_NOTIFICATIONS = "/user/queue/notifications";

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final TokenBlacklistService tokenBlacklistService;
    private final ChatPresenceService chatPresenceService;
    private final DealService dealService;

    public WebSocketAuthChannelInterceptor(
            JwtService jwtService,
            UserDetailsService userDetailsService,
            TokenBlacklistService tokenBlacklistService,
            ChatPresenceService chatPresenceService,
            // lazy: DealService needs the messaging template, which needs this interceptor
            @Lazy DealService dealService
    ) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.tokenBlacklistService = tokenBlacklistService;
        this.chatPresenceService = chatPresenceService;
        this.dealService = dealService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT || command == StompCommand.STOMP) {
            authenticate(accessor);
        } else if (command == StompCommand.SUBSCRIBE) {
            // Returning null drops the frame without tearing down the whole socket.
            return maySubscribe(accessor.getUser(), accessor.getDestination()) ? message : null;
        } else if (command == StompCommand.SEND) {
            String destination = accessor.getDestination();
            boolean allowed = isActive(accessor.getUser())
                    && destination != null && destination.startsWith("/app/");
            return allowed ? message : null;
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String authorization = accessor.getFirstNativeHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new AccessDeniedException("A token is required");
        }
        String token = authorization.substring(7).trim();
        UserDetails user;
        try {
            user = userDetailsService.loadUserByUsername(jwtService.extractUsername(token));
            if (tokenBlacklistService.isBlacklisted(token) || !user.isEnabled()
                    || !jwtService.isTokenValid(token, user)) {
                throw new AccessDeniedException("Token is not valid");
            }
        } catch (AccessDeniedException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new AccessDeniedException("Token is not valid", e);
        }
        accessor.setUser(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        if (accessor.getSessionId() != null) {
            chatPresenceService.userConnected(user.getUsername(), accessor.getSessionId());
        }
    }

    private boolean isActive(Principal principal) {
        if (principal == null) {
            return false;
        }
        try {
            return userDetailsService.loadUserByUsername(principal.getName()).isEnabled();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean maySubscribe(Principal principal, String destination) {
        if (destination == null || !isActive(principal)) {
            return false;
        }
        if (destination.equals(OWN_NOTIFICATIONS)) {
            return true;
        }
        Matcher deal = DEAL_TOPIC.matcher(destination);
        if (!deal.matches()) {
            return false;
        }
        try {
            dealService.requireParty(Integer.valueOf(deal.group(1)), principal.getName());
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
