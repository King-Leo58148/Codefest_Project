package com.codewithlouis.codefest_project.configs;

import com.codewithlouis.codefest_project.services.JwtService;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final com.codewithlouis.codefest_project.services.ChatPresenceService chatPresenceService;

    private final com.codewithlouis.codefest_project.services.TokenBlacklistService tokenBlacklistService;

    public WebSocketAuthChannelInterceptor(
            com.codewithlouis.codefest_project.services.TokenBlacklistService tokenBlacklistService,
            JwtService jwtService,
            UserDetailsService userDetailsService,
            com.codewithlouis.codefest_project.services.ChatPresenceService chatPresenceService
    ) {
        this.tokenBlacklistService = tokenBlacklistService;
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.chatPresenceService = chatPresenceService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
            String authorization = accessor.getFirstNativeHeader("Authorization");
            if (authorization != null && authorization.startsWith("Bearer ")) {
                String token = authorization.substring(7).trim();
                try {
                    String username = jwtService.extractUsername(token);
                    if (username != null) {
                        UserDetails userDetails = userDetailsService.loadUserByUsername(username);
                        if (!tokenBlacklistService.isBlacklisted(token) && userDetails.isEnabled()
                                && jwtService.isTokenValid(token, userDetails)) {
                            UsernamePasswordAuthenticationToken authentication =
                                    new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                            accessor.setUser(authentication);
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                            if (accessor.getSessionId() != null) {
                                chatPresenceService.userConnected(username, accessor.getSessionId());
                            }
                        }
                    }
                } catch (Exception ignored) {
                    // Invalid token should not prevent socket connection, but no Principal will be assigned.
                }
            }
        }
        return message;
    }
}
