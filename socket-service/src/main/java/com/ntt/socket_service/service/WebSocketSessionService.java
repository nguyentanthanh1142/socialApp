package com.ntt.socket_service.service;


import com.ntt.socket_service.entity.WebSocketSession;
import com.ntt.socket_service.repository.WebSocketSessionRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class WebSocketSessionService {
    WebSocketSessionRepository repository;
    public WebSocketSession createWebSocketSession(WebSocketSession session) {
        return repository.save(session);
    }
    public void deleteSession(String sessionId) {
        repository.deleteBySocketSessionId(sessionId);
    }

    public WebSocketSession updateWebSocketSession(WebSocketSession session) { return repository.save(session); }
    public WebSocketSession findBySocketSessionId(String sessionId) {
        return repository.findBySocketSessionId(sessionId);
    };

    public WebSocketSession findByUserIdAndDeviceId(String userId, String deviceId) { return repository.findByUserIdAndDeviceId(userId, deviceId); }
}
