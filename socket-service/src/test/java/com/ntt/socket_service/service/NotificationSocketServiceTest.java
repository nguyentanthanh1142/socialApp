package com.ntt.socket_service.service;

import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.common_lib.event.DomainNotificationEvent;
import com.ntt.socket_service.entity.WebSocketSession;
import com.ntt.socket_service.repository.WebSocketSessionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationSocketServiceTest {

    @Mock
    private WebSocketSessionRepository webSocketSessionRepository;

    @Mock
    private SocketIOServer socketIOServer;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private NotificationSocketService service;

    @Test
    @DisplayName("Gửi thông báo đến tất cả phiên đang mở của người nhận")
    void sendNotification_onlineSessions_sendsSerializedEvent() throws Exception {
        // Given
        String userId = "user-1";
        String firstSocketId = "00000000-0000-0000-0000-000000000011";
        String secondSocketId = "00000000-0000-0000-0000-000000000012";
        DomainNotificationEvent event = mock(DomainNotificationEvent.class);
        when(event.getUserId()).thenReturn(userId);
        when(webSocketSessionRepository.findAllByUserId(userId))
                .thenReturn(List.of(buildSession(userId, firstSocketId), buildSession(userId, secondSocketId)));
        SocketIOClient firstClient = mock(SocketIOClient.class);
        SocketIOClient secondClient = mock(SocketIOClient.class);
        when(socketIOServer.getClient(UUID.fromString(firstSocketId))).thenReturn(firstClient);
        when(socketIOServer.getClient(UUID.fromString(secondSocketId))).thenReturn(secondClient);
        when(firstClient.isChannelOpen()).thenReturn(true);
        when(secondClient.isChannelOpen()).thenReturn(true);
        when(objectMapper.writeValueAsString(event)).thenReturn("{\"notification\":\"serialized\"}");

        // When
        service.sendNotification(event);

        // Then
        ArgumentCaptor<DomainNotificationEvent> eventCaptor =
                ArgumentCaptor.forClass(DomainNotificationEvent.class);
        verify(objectMapper, org.mockito.Mockito.times(2)).writeValueAsString(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues()).containsExactly(event, event);
        verify(webSocketSessionRepository).findAllByUserId(userId);
        verify(firstClient).sendEvent("notification_message", "{\"notification\":\"serialized\"}");
        verify(secondClient).sendEvent("notification_message", "{\"notification\":\"serialized\"}");
    }

    @Test
    @DisplayName("Không gửi thông báo khi người nhận ngoại tuyến")
    void sendNotification_noOnlineSessions_skipsSocketLookup() throws Exception {
        // Given
        DomainNotificationEvent event = mock(DomainNotificationEvent.class);
        when(event.getUserId()).thenReturn("user-offline");
        when(webSocketSessionRepository.findAllByUserId("user-offline")).thenReturn(List.of());

        // When
        service.sendNotification(event);

        // Then
        verify(webSocketSessionRepository).findAllByUserId("user-offline");
        verify(socketIOServer, never()).getClient(any());
        verify(objectMapper, never()).writeValueAsString(any(DomainNotificationEvent.class));
    }

    @Test
    @DisplayName("Không gửi thông báo khi Socket.IO client không tồn tại hoặc đã đóng")
    void sendNotification_clientUnavailableOrClosed_skipsSerialization() throws Exception {
        // Given
        String missingSocketId = "00000000-0000-0000-0000-000000000013";
        String closedSocketId = "00000000-0000-0000-0000-000000000014";
        DomainNotificationEvent event = mock(DomainNotificationEvent.class);
        when(event.getUserId()).thenReturn("user-1");
        when(webSocketSessionRepository.findAllByUserId("user-1"))
                .thenReturn(List.of(buildSession("user-1", missingSocketId),
                        buildSession("user-1", closedSocketId)));
        when(socketIOServer.getClient(UUID.fromString(missingSocketId))).thenReturn(null);
        SocketIOClient closedClient = mock(SocketIOClient.class);
        when(socketIOServer.getClient(UUID.fromString(closedSocketId))).thenReturn(closedClient);
        when(closedClient.isChannelOpen()).thenReturn(false);

        // When
        service.sendNotification(event);

        // Then
        verify(socketIOServer).getClient(UUID.fromString(missingSocketId));
        verify(socketIOServer).getClient(UUID.fromString(closedSocketId));
        verify(objectMapper, never()).writeValueAsString(any(DomainNotificationEvent.class));
        verify(closedClient, never()).sendEvent(eq("notification_message"), any());
    }

    @Test
    @DisplayName("Báo lỗi khi mã phiên socket không phải UUID hợp lệ")
    void sendNotification_invalidSocketSessionId_throwsIllegalArgumentException() throws Exception {
        // Given
        DomainNotificationEvent event = mock(DomainNotificationEvent.class);
        when(event.getUserId()).thenReturn("user-1");
        when(webSocketSessionRepository.findAllByUserId("user-1"))
                .thenReturn(List.of(buildSession("user-1", "invalid-uuid")));

        // When / Then
        assertThatThrownBy(() -> service.sendNotification(event))
                .isExactlyInstanceOf(IllegalArgumentException.class);
        verify(socketIOServer, never()).getClient(any());
        verify(objectMapper, never()).writeValueAsString(any(DomainNotificationEvent.class));
    }

    @Test
    @DisplayName("Báo lỗi khi không thể tuần tự hóa thông báo")
    void sendNotification_serializationFails_throwsRuntimeException() throws Exception {
        // Given
        String socketId = "00000000-0000-0000-0000-000000000015";
        DomainNotificationEvent event = mock(DomainNotificationEvent.class);
        when(event.getUserId()).thenReturn("user-1");
        when(webSocketSessionRepository.findAllByUserId("user-1"))
                .thenReturn(List.of(buildSession("user-1", socketId)));
        SocketIOClient client = mock(SocketIOClient.class);
        when(socketIOServer.getClient(UUID.fromString(socketId))).thenReturn(client);
        when(client.isChannelOpen()).thenReturn(true);
        JsonProcessingException failure = mock(JsonProcessingException.class);
        when(objectMapper.writeValueAsString(event)).thenThrow(failure);

        // When / Then
        assertThatThrownBy(() -> service.sendNotification(event))
                .isExactlyInstanceOf(RuntimeException.class)
                .hasCause(failure);
        verify(client, never()).sendEvent(eq("notification_message"), any());
    }

    @Test
    @DisplayName("Báo lỗi khi sự kiện thông báo null")
    void sendNotification_nullEvent_throwsNullPointerException() {
        // Given
        DomainNotificationEvent event = null;

        // When / Then
        assertThatThrownBy(() -> service.sendNotification(event))
                .isExactlyInstanceOf(NullPointerException.class);
        verify(webSocketSessionRepository, never()).findAllByUserId(any());
    }

    private WebSocketSession buildSession(String userId, String socketSessionId) {
        return WebSocketSession.builder()
                .id("mongo-" + socketSessionId)
                .userId(userId)
                .socketSessionId(socketSessionId)
                .deviceId("device-1")
                .tabId("tab-1")
                .build();
    }
}
