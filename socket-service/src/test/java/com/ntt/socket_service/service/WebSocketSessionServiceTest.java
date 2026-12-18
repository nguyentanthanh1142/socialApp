package com.ntt.socket_service.service;

import com.ntt.socket_service.entity.WebSocketSession;
import com.ntt.socket_service.repository.WebSocketSessionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebSocketSessionServiceTest {

    @Mock
    private WebSocketSessionRepository repository;

    @InjectMocks
    private WebSocketSessionService service;

    @Test
    @DisplayName("Tạo phiên WebSocket mới và trả về kết quả lưu")
    void createWebSocketSession_validSession_returnsSavedSession() {
        // Given
        WebSocketSession session = buildSession("socket-session-1");
        WebSocketSession savedSession = buildSession("socket-session-1");
        savedSession.setId("mongo-session-1");
        when(repository.save(session)).thenReturn(savedSession);

        // When
        WebSocketSession result = service.createWebSocketSession(session);

        // Then
        assertThat(result).isSameAs(savedSession);
        verify(repository).save(session);
    }

    @Test
    @DisplayName("Xóa phiên theo đúng mã phiên socket")
    void deleteSession_validSessionId_deletesMatchingSession() {
        // Given
        String sessionId = "socket-session-1";

        // When
        service.deleteSession(sessionId);

        // Then
        verify(repository).deleteBySocketSessionId(sessionId);
    }

    @Test
    @DisplayName("Cập nhật phiên WebSocket và trả về kết quả lưu")
    void updateWebSocketSession_validSession_returnsSavedSession() {
        // Given
        WebSocketSession session = buildSession("socket-session-2");
        WebSocketSession savedSession = buildSession("socket-session-2");
        savedSession.setId("mongo-session-2");
        when(repository.save(session)).thenReturn(savedSession);

        // When
        WebSocketSession result = service.updateWebSocketSession(session);

        // Then
        assertThat(result).isSameAs(savedSession);
        verify(repository).save(session);
    }

    @Test
    @DisplayName("Tìm phiên theo mã phiên socket")
    void findBySocketSessionId_existingSession_returnsMatchingSession() {
        // Given
        String sessionId = "socket-session-3";
        WebSocketSession expectedSession = buildSession(sessionId);
        when(repository.findBySocketSessionId(sessionId)).thenReturn(expectedSession);

        // When
        WebSocketSession result = service.findBySocketSessionId(sessionId);

        // Then
        assertThat(result).isSameAs(expectedSession);
        verify(repository).findBySocketSessionId(sessionId);
    }

    @Test
    @DisplayName("Tìm phiên theo đúng mã người dùng và thiết bị")
    void findByUserIdAndDeviceId_existingSession_returnsMatchingSession() {
        // Given
        String userId = "user-1";
        String deviceId = "device-1";
        WebSocketSession expectedSession = buildSession("socket-session-4");
        when(repository.findByUserIdAndDeviceId(userId, deviceId)).thenReturn(expectedSession);

        // When
        WebSocketSession result = service.findByUserIdAndDeviceId(userId, deviceId);

        // Then
        assertThat(result).isSameAs(expectedSession);
        verify(repository).findByUserIdAndDeviceId(userId, deviceId);
    }

    @Test
    @DisplayName("Chuyển tiếp phiên null cho repository khi tạo phiên")
    void createWebSocketSession_nullSession_delegatesToRepository() {
        // Given
        when(repository.save(null)).thenReturn(null);

        // When
        WebSocketSession result = service.createWebSocketSession(null);

        // Then
        assertThat(result).isNull();
        verify(repository).save(null);
    }

    @Test
    @DisplayName("Chuyển tiếp mã phiên null khi xóa phiên")
    void deleteSession_nullSessionId_delegatesToRepository() {
        // Given
        String sessionId = null;

        // When
        service.deleteSession(sessionId);

        // Then
        verify(repository).deleteBySocketSessionId(sessionId);
    }

    @Test
    @DisplayName("Chuyển tiếp phiên null cho repository khi cập nhật phiên")
    void updateWebSocketSession_nullSession_delegatesToRepository() {
        // Given
        when(repository.save(null)).thenReturn(null);

        // When
        WebSocketSession result = service.updateWebSocketSession(null);

        // Then
        assertThat(result).isNull();
        verify(repository).save(null);
    }

    @Test
    @DisplayName("Chuyển tiếp mã phiên null khi tìm kiếm theo mã phiên socket")
    void findBySocketSessionId_nullSessionId_delegatesToRepository() {
        // Given
        when(repository.findBySocketSessionId(null)).thenReturn(null);

        // When
        WebSocketSession result = service.findBySocketSessionId(null);

        // Then
        assertThat(result).isNull();
        verify(repository).findBySocketSessionId(null);
    }

    @Test
    @DisplayName("Chuyển tiếp mã người dùng và thiết bị null khi tìm kiếm")
    void findByUserIdAndDeviceId_nullIdentifiers_delegatesToRepository() {
        // Given
        when(repository.findByUserIdAndDeviceId(null, null)).thenReturn(null);

        // When
        WebSocketSession result = service.findByUserIdAndDeviceId(null, null);

        // Then
        assertThat(result).isNull();
        verify(repository).findByUserIdAndDeviceId(null, null);
    }

    private WebSocketSession buildSession(String socketSessionId) {
        return WebSocketSession.builder()
                .id("mongo-" + socketSessionId)
                .userId("user-1")
                .socketSessionId(socketSessionId)
                .deviceId("device-1")
                .tabId("tab-1")
                .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                .build();
    }
}
