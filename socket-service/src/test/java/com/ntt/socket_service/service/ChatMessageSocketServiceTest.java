package com.ntt.socket_service.service;

import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.common_lib.event.chat.ChatMessageEvent;
import com.ntt.common_lib.event.chat.ChatMessagePayload;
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
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatMessageSocketServiceTest {

    @Mock
    private WebSocketSessionRepository webSocketSessionRepository;

    @Mock
    private SocketIOServer socketIOServer;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private ChatMessageSocketService service;

    @Test
    @DisplayName("Gửi tin nhắn đến các phiên đang mở và đánh dấu người gửi")
    void sendMessage_validEventWithOpenSessions_sendsPersonalizedPayloads() throws Exception {
        // Given
        String senderSocketId = "00000000-0000-0000-0000-000000000001";
        String recipientSocketId = "00000000-0000-0000-0000-000000000002";
        List<String> participants = List.of("sender-1", "recipient-1");
        ChatMessagePayload originalPayload = mock(ChatMessagePayload.class);
        ChatMessageEvent event = buildEvent("conversation-1", participants, originalPayload);
        Object sender = buildSender("sender-1");
        doReturn(sender).when(originalPayload).getSender();
        when(originalPayload.getId()).thenReturn("message-1");
        when(originalPayload.getContent()).thenReturn("Hello");

        WebSocketSession senderSession = buildSession("sender-1", senderSocketId);
        WebSocketSession recipientSession = buildSession("recipient-1", recipientSocketId);
        when(webSocketSessionRepository.findAllByUserIdIn(participants))
                .thenReturn(List.of(senderSession, recipientSession));

        SocketIOClient senderClient = mock(SocketIOClient.class);
        SocketIOClient recipientClient = mock(SocketIOClient.class);
        when(socketIOServer.getClient(UUID.fromString(senderSocketId))).thenReturn(senderClient);
        when(socketIOServer.getClient(UUID.fromString(recipientSocketId))).thenReturn(recipientClient);
        when(senderClient.isChannelOpen()).thenReturn(true);
        when(recipientClient.isChannelOpen()).thenReturn(true);
        when(objectMapper.writeValueAsString(any(ChatMessageEvent.class))).thenReturn("{\"message\":\"serialized\"}");

        // When
        service.sendMessage(event);

        // Then
        ArgumentCaptor<ChatMessageEvent> eventCaptor = ArgumentCaptor.forClass(ChatMessageEvent.class);
        verify(objectMapper, org.mockito.Mockito.times(2)).writeValueAsString(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues())
                .extracting(outbound -> outbound.getPayload().isMe())
                .containsExactly(true, false);
        assertThat(eventCaptor.getAllValues())
                .allSatisfy(outbound -> {
                    assertThat(outbound.getConversationId()).isEqualTo("conversation-1");
                    assertThat(outbound.getParticipants()).isEqualTo(participants);
                    assertThat(outbound.getPayload().getId()).isEqualTo("message-1");
                    assertThat(outbound.getPayload().getContent()).isEqualTo("Hello");
                });
        verify(senderClient).sendEvent("chat_message", "{\"message\":\"serialized\"}");
        verify(recipientClient).sendEvent("chat_message", "{\"message\":\"serialized\"}");
        verify(webSocketSessionRepository).findAllByUserIdIn(participants);
    }

    @Test
    @DisplayName("Bỏ qua sự kiện tin nhắn null")
    void sendMessage_nullEvent_skipsPush() {
        // Given
        ChatMessageEvent event = null;

        // When
        service.sendMessage(event);

        // Then
        verify(webSocketSessionRepository, never()).findAllByUserIdIn(any());
        verify(socketIOServer, never()).getClient(any());
    }

    @Test
    @DisplayName("Bỏ qua sự kiện không có payload")
    void sendMessage_eventWithoutPayload_skipsPush() {
        // Given
        ChatMessageEvent event = buildEvent("conversation-1", List.of("user-1"), null);

        // When
        service.sendMessage(event);

        // Then
        verify(webSocketSessionRepository, never()).findAllByUserIdIn(any());
        verify(socketIOServer, never()).getClient(any());
    }

    @Test
    @DisplayName("Bỏ qua danh sách người tham gia null hoặc rỗng")
    void sendMessage_nullOrEmptyParticipants_skipsRepositoryLookup() {
        // Given
        ChatMessagePayload payload = mock(ChatMessagePayload.class);
        ChatMessageEvent withoutParticipants = buildEvent("conversation-1", null, payload);
        ChatMessageEvent withoutMembers = buildEvent("conversation-1", List.of(), payload);

        // When
        service.sendMessage(withoutParticipants);
        service.sendMessage(withoutMembers);

        // Then
        verify(webSocketSessionRepository, never()).findAllByUserIdIn(any());
        verify(socketIOServer, never()).getClient(any());
    }

    @Test
    @DisplayName("Bỏ qua khi không tìm thấy phiên trực tuyến")
    void sendMessage_noOnlineSessions_skipsSocketLookup() throws Exception {
        // Given
        List<String> participants = List.of("user-1");
        ChatMessageEvent event = buildEvent("conversation-1", participants, mock(ChatMessagePayload.class));
        when(webSocketSessionRepository.findAllByUserIdIn(participants)).thenReturn(List.of());

        // When
        service.sendMessage(event);

        // Then
        verify(webSocketSessionRepository).findAllByUserIdIn(participants);
        verify(socketIOServer, never()).getClient(any());
        verify(objectMapper, never()).writeValueAsString(any(ChatMessageEvent.class));
    }

    @Test
    @DisplayName("Bỏ qua phiên có mã socket null hoặc không hợp lệ")
    void sendMessage_invalidSessionIds_skipsSocketLookupForInvalidIds() throws Exception {
        // Given
        List<String> participants = List.of("user-1", "user-2");
        ChatMessageEvent event = buildEvent("conversation-1", participants, mock(ChatMessagePayload.class));
        when(webSocketSessionRepository.findAllByUserIdIn(participants))
                .thenReturn(List.of(buildSession("user-1", null),
                        buildSession("user-2", "not-a-uuid")));

        // When
        service.sendMessage(event);

        // Then
        verify(webSocketSessionRepository).findAllByUserIdIn(participants);
        verify(socketIOServer, never()).getClient(any());
        verify(objectMapper, never()).writeValueAsString(any(ChatMessageEvent.class));
    }

    @Test
    @DisplayName("Bỏ qua phiên khi client không tồn tại hoặc đang đóng")
    void sendMessage_clientUnavailableOrClosed_skipsSending() throws Exception {
        // Given
        String missingClientId = "00000000-0000-0000-0000-000000000003";
        String closedClientId = "00000000-0000-0000-0000-000000000004";
        List<String> participants = List.of("user-1", "user-2");
        ChatMessageEvent event = buildEvent("conversation-1", participants, mock(ChatMessagePayload.class));
        when(webSocketSessionRepository.findAllByUserIdIn(participants))
                .thenReturn(List.of(buildSession("user-1", missingClientId),
                        buildSession("user-2", closedClientId)));
        when(socketIOServer.getClient(UUID.fromString(missingClientId))).thenReturn(null);
        SocketIOClient closedClient = mock(SocketIOClient.class);
        when(socketIOServer.getClient(UUID.fromString(closedClientId))).thenReturn(closedClient);
        when(closedClient.isChannelOpen()).thenReturn(false);

        // When
        service.sendMessage(event);

        // Then
        verify(socketIOServer).getClient(UUID.fromString(missingClientId));
        verify(socketIOServer).getClient(UUID.fromString(closedClientId));
        verify(objectMapper, never()).writeValueAsString(any(ChatMessageEvent.class));
        verify(closedClient, never()).sendEvent(eq("chat_message"), any());
    }

    @Test
    @DisplayName("Báo lỗi khi không thể tuần tự hóa sự kiện gửi đi")
    void sendMessage_serializationFails_throwsRuntimeException() throws Exception {
        // Given
        String socketId = "00000000-0000-0000-0000-000000000005";
        List<String> participants = List.of("user-1");
        ChatMessageEvent event = buildEvent("conversation-1", participants, mock(ChatMessagePayload.class));
        WebSocketSession session = buildSession("user-1", socketId);
        SocketIOClient client = mock(SocketIOClient.class);
        JsonProcessingException failure = mock(JsonProcessingException.class);
        when(webSocketSessionRepository.findAllByUserIdIn(participants)).thenReturn(List.of(session));
        when(socketIOServer.getClient(UUID.fromString(socketId))).thenReturn(client);
        when(client.isChannelOpen()).thenReturn(true);
        when(objectMapper.writeValueAsString(any(ChatMessageEvent.class))).thenThrow(failure);

        // When / Then
        assertThatThrownBy(() -> service.sendMessage(event))
                .isExactlyInstanceOf(RuntimeException.class)
                .hasMessage("Failed to serialize ChatMessageEvent")
                .hasCause(failure);
        verify(client, never()).sendEvent(eq("chat_message"), any());
    }

    private ChatMessageEvent buildEvent(String conversationId, List<String> participants,
                                        ChatMessagePayload payload) {
        ChatMessageEvent event = mock(ChatMessageEvent.class);
        lenient().when(event.getConversationId()).thenReturn(conversationId);
        lenient().when(event.getParticipants()).thenReturn(participants);
        lenient().when(event.getPayload()).thenReturn(payload);
        return event;
    }

    private WebSocketSession buildSession(String userId, String socketSessionId) {
        return WebSocketSession.builder()
                .id("mongo-" + userId)
                .userId(userId)
                .socketSessionId(socketSessionId)
                .deviceId("device-1")
                .tabId("tab-1")
                .build();
    }

    private Object buildSender(String senderId) throws ReflectiveOperationException {
        Class<?> senderType = ChatMessagePayload.class.getMethod("getSender").getReturnType();
        Object sender = mock(senderType);
        when(senderType.getMethod("getId").invoke(sender)).thenReturn(senderId);
        return sender;
    }
}
