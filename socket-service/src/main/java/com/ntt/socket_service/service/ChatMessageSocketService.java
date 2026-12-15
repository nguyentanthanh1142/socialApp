package com.ntt.socket_service.service;

import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.common_lib.event.chat.ChatMessageEvent;
import com.ntt.common_lib.event.chat.ChatMessagePayload;
import com.ntt.socket_service.entity.WebSocketSession;
import com.ntt.socket_service.repository.WebSocketSessionRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ChatMessageSocketService {

    WebSocketSessionRepository webSocketSessionRepository;
    SocketIOServer socketIOServer;
    ObjectMapper objectMapper;

    public void sendMessage(ChatMessageEvent event) {
        if (event == null || event.getPayload() == null) {
            log.warn("Received null ChatMessageEvent or payload, skipping realtime push");
            return;
        }

        List<String> participants = event.getParticipants();
        if (participants == null || participants.isEmpty()) {
            log.warn("ChatMessageEvent has no participants, skipping realtime push");
            return;
        }

        List<WebSocketSession> sessions = webSocketSessionRepository.findAllByUserIdIn(participants);
        if (sessions.isEmpty()) {
            log.info("Users {} are offline, skipping realtime push", participants);
            return;
        }

        String senderId = event.getPayload().getSender() != null
                ? event.getPayload().getSender().getId()
                : null;

        for (WebSocketSession session : sessions) {
            if (session.getSocketSessionId() == null) {
                continue;
            }

            UUID socketUuid;
            try {
                socketUuid = UUID.fromString(session.getSocketSessionId());
            } catch (IllegalArgumentException ex) {
                log.warn("Invalid socketSessionId format: {}", session.getSocketSessionId());
                continue;
            }

            SocketIOClient client = socketIOServer.getClient(socketUuid);
            if (client != null && client.isChannelOpen()) {
                try {
                    ChatMessagePayload originalPayload = event.getPayload();
                    boolean isMe = senderId != null && senderId.equals(session.getUserId());

                    ChatMessagePayload payloadCopy = ChatMessagePayload.builder()
                            .id(originalPayload.getId())
                            .sender(originalPayload.getSender())
                            .type(originalPayload.getType())
                            .content(originalPayload.getContent())
                            .mediaUrl(originalPayload.getMediaUrl())
                            .createdDate(originalPayload.getCreatedDate())
                            .me(isMe)
                            .build();

                    ChatMessageEvent outboundEvent = ChatMessageEvent.builder()
                            .conversationId(event.getConversationId())
                            .payload(payloadCopy)
                            .participants(event.getParticipants())
                            .build();

                    String jsonPayload = objectMapper.writeValueAsString(outboundEvent);
                    client.sendEvent("chat_message", jsonPayload);
                } catch (JsonProcessingException e) {
                    throw new RuntimeException("Failed to serialize ChatMessageEvent", e);
                }
            }
        }
    }
}