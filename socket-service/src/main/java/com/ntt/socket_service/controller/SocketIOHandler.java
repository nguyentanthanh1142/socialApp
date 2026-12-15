package com.ntt.socket_service.controller;

import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.corundumstudio.socketio.annotation.OnConnect;
import com.corundumstudio.socketio.annotation.OnDisconnect;
import com.corundumstudio.socketio.annotation.OnEvent;
import com.ntt.socket_service.dto.request.IntrospectRequest;
import com.ntt.socket_service.entity.WebSocketSession;
import com.ntt.socket_service.service.IdentityService;
import com.ntt.socket_service.service.UserPresenceService;
import com.ntt.socket_service.service.WebSocketSessionService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SocketIOHandler {
    SocketIOServer server;
    IdentityService identityService;
    WebSocketSessionService webSocketSessionService;
    UserPresenceService userPresenceService;

    private final ExecutorService socketWorkerPool = Executors.newFixedThreadPool(
            Math.max(4, Runtime.getRuntime().availableProcessors() * 2),
            r -> {
                Thread t = new Thread(r);
                t.setName("socket-io-worker-" + t.getId());
                t.setDaemon(true);
                return t;
            }
    );

    private static final String ATTR_USER_ID = "userId";
    private static final String ATTR_PENDING_ROOMS = "pendingRooms";

    @OnConnect
    public void clientConnected(SocketIOClient client) {
        var handshakeData = client.getHandshakeData();
        var headers = handshakeData.getHttpHeaders();
        Object authToken = handshakeData.getAuthToken();

        String rawToken = firstNonBlank(
                extractTokenFromAuth(authToken),
                extractBearerToken(headers.get("Authorization")),
                handshakeData.getSingleUrlParam("token")
        );

        String deviceId = firstNonBlank(
                headers.get("X-Device-Id"),
                extractFieldFromAuth(authToken, "deviceId"),
                handshakeData.getSingleUrlParam("deviceId")
        );

        String tabId = firstNonBlank(
                headers.get("X-Tab-Id"),
                extractFieldFromAuth(authToken, "tabId"),
                handshakeData.getSingleUrlParam("tabId")
        );

        if (rawToken == null || rawToken.isBlank()) {
            log.warn("Client connected without token: {}", client.getSessionId());
            client.disconnect();
            return;
        }

        final String token = rawToken.trim();

        String effectiveDeviceId = (deviceId != null && !deviceId.isBlank())
                ? deviceId
                : "unknown-device-" + client.getSessionId();

        socketWorkerPool.submit(() -> {
            try {
                var introspectResponse = identityService.introspect(IntrospectRequest.builder()
                        .token(token).build());

                if (introspectResponse == null || !introspectResponse.isValid()) {
                    log.warn("Invalid or null introspect response for client: {}", client.getSessionId());
                    client.disconnect();
                    return;
                }

                String userId = introspectResponse.getUserId();
                if (userId == null || userId.isBlank()) {
                    log.warn("Missing userId in introspect response for client: {}", client.getSessionId());
                    client.disconnect();
                    return;
                }

                String newSocketId = client.getSessionId().toString();
                client.set(ATTR_USER_ID, userId);
                joinPendingRooms(client, userId);
                log.info("Client connected: user={}, device={}, socket={}", userId, effectiveDeviceId, newSocketId);

                WebSocketSession existing = webSocketSessionService.findByUserIdAndDeviceId(userId, effectiveDeviceId);
                String oldSocketId = (existing != null) ? existing.getSocketSessionId() : null;

                if (oldSocketId != null && !oldSocketId.equals(newSocketId)) {
                    log.info("Found old session for device -> cleaning up old socket: {}", oldSocketId);
                    webSocketSessionService.deleteSession(oldSocketId);
                    disconnectSocketQuietly(oldSocketId);
                }

                WebSocketSession webSocketSession = WebSocketSession.builder()
                        .socketSessionId(newSocketId)
                        .userId(userId)
                        .deviceId(effectiveDeviceId)
                        .tabId(tabId)
                        .createdAt(Instant.now())
                        .build();

                webSocketSessionService.createWebSocketSession(webSocketSession);
                log.info("WebSocket session created: {}", webSocketSession.getId());

                if (oldSocketId != null && !oldSocketId.equals(newSocketId)) {
                    userPresenceService.handleUserDisconnect(userId, oldSocketId);
                }

                boolean justOnline = userPresenceService.handleUserConnect(userId, newSocketId);

                if (justOnline) {
                    server.getBroadcastOperations().sendEvent("user_presence_changed", Map.of(
                            "userId", userId,
                            "status", "ONLINE",
                            "lastSeen", ""
                    ));
                }
            } catch (Exception e) {
                log.error("Error during socket connection for client: {}", client.getSessionId(), e);
                client.disconnect();
            }
        });
    }

    @OnDisconnect
    public void clientDisconnected(SocketIOClient client) {
        String socketSessionId = client.getSessionId().toString();
        log.info("Client disConnected: {}", socketSessionId);

        socketWorkerPool.submit(() -> {
            try {
                var session = webSocketSessionService.findBySocketSessionId(socketSessionId);
                webSocketSessionService.deleteSession(socketSessionId);
                if (session != null) {
                    String userId = session.getUserId();
                    boolean justOffline = userPresenceService.handleUserDisconnect(userId, socketSessionId);
                    if (justOffline) {
                        log.info("User {} is fully disconnected", userId);
                        var presence = userPresenceService.getUserPresence(userId);
                        server.getBroadcastOperations().sendEvent("user_presence_changed", presence);
                    }
                }
            } catch (Exception e) {
                log.error("Error during socket disconnection", e);
            }
        });
    }

    @OnEvent("typing_start")
    public void onTypingStart(SocketIOClient client, Map<String, Object> data) {
        if (data == null) {
            return;
        }
        Object rawConversationId = data.get("conversationId");
        Object rawIsTyping = data.get("isTyping");

        if (!(rawConversationId instanceof String conversationId) || conversationId.isBlank()) {
            return;
        }
        boolean isTyping = rawIsTyping instanceof Boolean b && b;

        log.info("User typing event in conversation {}: isTyping={}", conversationId, isTyping);

        for (SocketIOClient c : server.getRoomOperations(conversationId).getClients()) {
            if (!c.getSessionId().equals(client.getSessionId())) {
                c.sendEvent("user_typing", Map.of(
                        "conversationId", conversationId,
                        "isTyping", isTyping
                ));
            }
        }
    }

    @OnEvent("join_room")
    public void onJoinRoom(SocketIOClient client, Map<String, Object> data) {
        if (data == null) {
            return;
        }
        Object rawConversationId = data.get("conversationId");
        if (!(rawConversationId instanceof String conversationId) || conversationId.isBlank()) {
            return;
        }

        String userId = client.get(ATTR_USER_ID);
        if (userId != null) {
            // TODO: Khi nối DB/service phòng chat, kiểm tra userId có thuộc conversationId không trước khi joinRoom
            client.joinRoom(conversationId);
            log.info("Client {} (user: {}) joined room: {}", client.getSessionId(), userId, conversationId);
            return;
        }

        // Handle join_room arriving before async introspect finishes setting userId
        Set<String> pendingRooms = getOrCreatePendingRooms(client);
        pendingRooms.add(conversationId);
        // Re-check in case userId was set concurrently while adding to pendingRooms
        String resolvedUserId = client.get(ATTR_USER_ID);
        if (resolvedUserId != null && pendingRooms.remove(conversationId)) {
            client.joinRoom(conversationId);
            log.info("Client {} (user: {}) joined room: {}", client.getSessionId(), resolvedUserId, conversationId);
        }
    }

    @PostConstruct
    public void startServer() {
        server.addListeners(this);
        server.start();
        log.info("SocketIO Server started");
    }

    @PreDestroy
    public void destroy() {
        server.stop();
        socketWorkerPool.shutdownNow();
        log.info("SocketIO Server stopped");
    }

    private void disconnectSocketQuietly(String socketSessionId) {
        try {
            SocketIOClient oldClient = server.getClient(UUID.fromString(socketSessionId));
            if (oldClient != null) {
                oldClient.disconnect();
            }
        } catch (IllegalArgumentException ignored) {
        }
    }

    private String extractBearerToken(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            return null;
        }

        String trimmed = authHeader.trim();
        String prefix = "Bearer ";

        if (trimmed.regionMatches(true, 0, prefix, 0, prefix.length())) {
            String token = trimmed.substring(prefix.length()).trim();
            return token.isEmpty() ? null : token;
        }

        if (trimmed.contains(" ")) {
            return null;
        }

        return trimmed;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private String extractTokenFromAuth(Object authToken) {
        if (authToken instanceof String str) {
            return extractBearerToken(str);
        }
        return extractBearerToken(extractFieldFromAuth(authToken, "token"));
    }

    private String extractFieldFromAuth(Object authToken, String key) {
        if (authToken instanceof Map<?, ?> map) {
            Object value = map.get(key);
            if (value instanceof String str && !str.isBlank()) {
                return str.trim();
            }
        }
        return null;
    }

    private Set<String> getOrCreatePendingRooms(SocketIOClient client) {
        Set<String> existing = client.get(ATTR_PENDING_ROOMS);
        if (existing != null) {
            return existing;
        }
        synchronized (client) {
            existing = client.get(ATTR_PENDING_ROOMS);
            if (existing == null) {
                existing = ConcurrentHashMap.newKeySet();
                client.set(ATTR_PENDING_ROOMS, existing);
            }
            return existing;
        }
    }

    private void joinPendingRooms(SocketIOClient client, String userId) {
        Set<String> pendingRooms = client.get(ATTR_PENDING_ROOMS);
        if (pendingRooms == null || pendingRooms.isEmpty()) {
            return;
        }
        for (String conversationId : pendingRooms) {
            if (pendingRooms.remove(conversationId) && conversationId != null && !conversationId.isBlank()) {
                client.joinRoom(conversationId);
                log.info("Client {} (user: {}) joined pending room: {}", client.getSessionId(), userId, conversationId);
            }
        }
    }
}