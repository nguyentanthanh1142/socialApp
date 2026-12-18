package com.ntt.chat_service.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.chat_service.dto.repuest.ChatMessageRequest;
import com.ntt.chat_service.dto.response.ChatMessageResponse;
import com.ntt.chat_service.entity.ChatMessage;
import com.ntt.chat_service.entity.Conversation;
import com.ntt.chat_service.entity.ParticipantInfo;
import com.ntt.chat_service.exception.ChatErrorCode;
import com.ntt.chat_service.mapper.ChatMessageMapper;
import com.ntt.chat_service.repository.ChatMessageRepository;
import com.ntt.chat_service.repository.ConversationRepository;
import com.ntt.chat_service.repository.htppclient.ProfileClient;
import com.ntt.chat_service.dto.response.UserProfileResponse;
import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.common_lib.enums.ChatMessageType;
import com.ntt.common_lib.event.chat.ChatMessageEvent;
import com.ntt.common_lib.exception.AppException;
import com.ntt.common_web.exception.CommonErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatMessageServiceTest {
    private static final String USER_ID = "alice";
    private static final String RECIPIENT_ID = "bob";
    private static final String CONVERSATION_ID = "conversation-1";

    @Mock
    private ChatMessageRepository repository;
    @Mock
    private ChatMessageMapper chatMessageMapper;
    @Mock
    private ConversationRepository conversationRepository;
    @Mock
    private ProfileClient profileClient;
    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private Authentication authentication;

    @InjectMocks
    private ChatMessageService service;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(authentication);
        lenient().when(authentication.getName()).thenReturn(USER_ID);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Lấy tin nhắn khi là thành viên trả về trạng thái người gửi")
    void getMessages_userIsParticipant_returnsMappedMessages() {
        // Given
        Conversation conversation = buildConversation(CONVERSATION_ID, USER_ID, RECIPIENT_ID);
        ChatMessage mine = buildMessage("message-1", USER_ID);
        ChatMessage theirs = buildMessage("message-2", RECIPIENT_ID);
        ChatMessageResponse myResponse = buildResponse("message-1");
        ChatMessageResponse theirResponse = buildResponse("message-2");
        when(conversationRepository.findById(CONVERSATION_ID)).thenReturn(Optional.of(conversation));
        when(repository.findAllByConversationIdOrderByCreatedDateDesc(CONVERSATION_ID))
                .thenReturn(List.of(mine, theirs));
        when(chatMessageMapper.toChatMessageResponse(mine)).thenReturn(myResponse);
        when(chatMessageMapper.toChatMessageResponse(theirs)).thenReturn(theirResponse);

        // When
        List<ChatMessageResponse> result = service.getMessages(CONVERSATION_ID);

        // Then
        assertThat(result).containsExactly(myResponse, theirResponse);
        assertThat(result).extracting(ChatMessageResponse::isMe).containsExactly(true, false);
        verify(conversationRepository).findById(CONVERSATION_ID);
        verify(repository).findAllByConversationIdOrderByCreatedDateDesc(CONVERSATION_ID);
        verify(chatMessageMapper).toChatMessageResponse(mine);
        verify(chatMessageMapper).toChatMessageResponse(theirs);
    }

    @Test
    @DisplayName("Lấy tin nhắn khi hội thoại không tồn tại báo lỗi")
    void getMessages_conversationMissing_throwsNotFound() {
        // Given
        when(conversationRepository.findById(CONVERSATION_ID)).thenReturn(Optional.empty());

        // When
        // Then
        assertThatThrownBy(() -> service.getMessages(CONVERSATION_ID))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ChatErrorCode.CONVERSATION_NOT_FOUND);
        verify(repository, never()).findAllByConversationIdOrderByCreatedDateDesc(any());
        verifyNoInteractions(chatMessageMapper, profileClient, kafkaTemplate);
    }

    @Test
    @DisplayName("Lấy tin nhắn khi không phải thành viên báo lỗi")
    void getMessages_userIsNotParticipant_throwsNotFound() {
        // Given
        when(conversationRepository.findById(CONVERSATION_ID))
                .thenReturn(Optional.of(buildConversation(CONVERSATION_ID, RECIPIENT_ID, "carol")));

        // When
        // Then
        assertThatThrownBy(() -> service.getMessages(CONVERSATION_ID))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ChatErrorCode.CONVERSATION_NOT_FOUND);
        verify(repository, never()).findAllByConversationIdOrderByCreatedDateDesc(any());
        verifyNoInteractions(chatMessageMapper, profileClient, kafkaTemplate);
    }

    @Test
    @DisplayName("Lấy tin nhắn khi thiếu SecurityContext ném lỗi và không gọi phụ thuộc")
    void getMessages_securityContextMissing_throwsNullPointerException() {
        // Given
        SecurityContextHolder.clearContext();

        // When
        // Then
        assertThatThrownBy(() -> service.getMessages(CONVERSATION_ID))
                .isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(repository, chatMessageMapper, conversationRepository, profileClient, kafkaTemplate);
    }

    @Test
    @DisplayName("Lấy tin nhắn khi Authentication null ném lỗi và không gọi phụ thuộc")
    void getMessages_authenticationMissing_throwsNullPointerException() {
        // Given
        SecurityContextHolder.getContext().setAuthentication(null);

        // When
        // Then
        assertThatThrownBy(() -> service.getMessages(CONVERSATION_ID))
                .isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(repository, chatMessageMapper, conversationRepository, profileClient, kafkaTemplate);
    }

    @Test
    @DisplayName("Tạo tin nhắn trong hội thoại có sẵn lưu và phát đúng sự kiện")
    void create_existingConversation_savesMessageAndPublishesEvent() throws JsonProcessingException {
        // Given
        ChatMessageRequest request = buildRequest("hello", CONVERSATION_ID, null);
        Conversation conversation = buildConversation(CONVERSATION_ID, USER_ID, RECIPIENT_ID);
        UserProfileResponse user = buildProfile(USER_ID, "alice-user");
        ChatMessage mappedMessage = ChatMessage.builder()
                .conversationId(CONVERSATION_ID)
                .message("hello")
                .build();
        ChatMessageResponse mappedResponse = buildResponse("message-1");
        when(conversationRepository.findById(CONVERSATION_ID)).thenReturn(Optional.of(conversation));
        when(profileClient.getProfile(USER_ID)).thenReturn(buildProfileResponse(user));
        when(chatMessageMapper.toChatMessage(request)).thenReturn(mappedMessage);
        when(repository.save(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage saved = invocation.getArgument(0);
            saved.setId("message-1");
            return saved;
        });
        when(chatMessageMapper.toChatMessageResponse(mappedMessage)).thenReturn(mappedResponse);

        // When
        ChatMessageResponse result = service.create(request);

        // Then
        assertThat(result).isSameAs(mappedResponse);
        assertThat(result.isMe()).isTrue();
        assertThat(request.getConversationId()).isEqualTo(CONVERSATION_ID);

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(repository).save(messageCaptor.capture());
        ChatMessage savedMessage = messageCaptor.getValue();
        assertThat(savedMessage.getConversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(savedMessage.getMessage()).isEqualTo("hello");
        assertThat(savedMessage.getId()).isEqualTo("message-1");
        assertThat(savedMessage.getCreatedDate()).isNotNull();
        assertThat(savedMessage.getSender().getUserId()).isEqualTo(USER_ID);
        assertThat(savedMessage.getSender().getUsername()).isEqualTo("alice-user");
        assertThat(savedMessage.getSender().getFirstName()).isEqualTo(USER_ID + "-first");
        assertThat(savedMessage.getSender().getLastName()).isEqualTo(USER_ID + "-last");
        assertThat(savedMessage.getSender().getAvatarUrl()).isEqualTo(USER_ID + "-avatar");

        ArgumentCaptor<ChatMessageEvent> eventCaptor = ArgumentCaptor.forClass(ChatMessageEvent.class);
        verify(kafkaTemplate).send(eq("chat-topic"), eventCaptor.capture());
        ChatMessageEvent event = eventCaptor.getValue();
        assertThat(event.getConversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(event.getParticipants()).containsExactly(USER_ID, RECIPIENT_ID);
        assertThat(event.getPayload().getId()).isEqualTo("message-1");
        assertThat(event.getPayload().getContent()).isEqualTo("hello");
        assertThat(event.getPayload().getMediaUrl()).isEmpty();
        assertThat(event.getPayload().getType()).isEqualTo(ChatMessageType.TEXT);
        assertThat(event.getPayload().getSender().getId()).isEqualTo(USER_ID);
        assertThat(event.getPayload().getSender().getName()).isEqualTo("alice-user");
        assertThat(event.getPayload().getCreatedDate()).isEqualTo(savedMessage.getCreatedDate());
        verify(conversationRepository).findById(CONVERSATION_ID);
        verify(profileClient).getProfile(USER_ID);
        verify(chatMessageMapper).toChatMessage(request);
        verify(chatMessageMapper).toChatMessageResponse(mappedMessage);
    }

    @Test
    @DisplayName("Tạo tin nhắn khi hội thoại được chỉ định không tồn tại báo lỗi")
    void create_conversationIdMissing_throwsNotFound() {
        // Given
        ChatMessageRequest request = buildRequest("hello", CONVERSATION_ID, null);
        when(conversationRepository.findById(CONVERSATION_ID)).thenReturn(Optional.empty());

        // When
        // Then
        assertThatThrownBy(() -> service.create(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ChatErrorCode.CONVERSATION_NOT_FOUND);
        verifyNoInteractions(profileClient, chatMessageMapper, kafkaTemplate);
        verify(repository, never()).save(any(ChatMessage.class));
    }

    @Test
    @DisplayName("Tạo tin nhắn khi không thuộc hội thoại báo lỗi")
    void create_userIsNotParticipant_throwsNotFound() {
        // Given
        ChatMessageRequest request = buildRequest("hello", CONVERSATION_ID, null);
        when(conversationRepository.findById(CONVERSATION_ID))
                .thenReturn(Optional.of(buildConversation(CONVERSATION_ID, RECIPIENT_ID, "carol")));

        // When
        // Then
        assertThatThrownBy(() -> service.create(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ChatErrorCode.CONVERSATION_NOT_FOUND);
        verifyNoInteractions(profileClient, chatMessageMapper, kafkaTemplate);
        verify(repository, never()).save(any(ChatMessage.class));
    }

    @Test
    @DisplayName("Tạo tin nhắn khi thiếu hội thoại và người nhận báo lỗi")
    void create_missingConversationAndRecipient_throwsNotFound() {
        // Given
        ChatMessageRequest request = buildRequest("hello", "  ", null);

        // When
        // Then
        assertThatThrownBy(() -> service.create(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ChatErrorCode.CONVERSATION_NOT_FOUND);
        verifyNoInteractions(conversationRepository, profileClient, chatMessageMapper, repository, kafkaTemplate);
    }

    @Test
    @DisplayName("Tạo hội thoại trực tiếp với chính mình báo lỗi")
    void create_recipientIsCurrentUser_throwsUncategorizedException() {
        // Given
        ChatMessageRequest request = buildRequest("hello", null, USER_ID);

        // When
        // Then
        assertThatThrownBy(() -> service.create(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UNCATEGORIZED_EXCEPTION);
        verifyNoInteractions(conversationRepository, profileClient, chatMessageMapper, repository, kafkaTemplate);
    }

    @Test
    @DisplayName("Tạo hội thoại trực tiếp mới sắp xếp thành viên và phát sự kiện")
    void create_newDirectConversation_createsSortedConversationAndPublishesEvent()
            throws JsonProcessingException {
        // Given
        ChatMessageRequest request = buildRequest("hello", null, RECIPIENT_ID);
        UserProfileResponse senderProfile = buildProfile(USER_ID, "alice-user");
        UserProfileResponse recipientProfile = buildProfile(RECIPIENT_ID, "bob-user");
        when(conversationRepository.findByParticipantsHash("alice-bob")).thenReturn(Optional.empty());
        when(profileClient.getProfile(USER_ID)).thenReturn(buildProfileResponse(senderProfile));
        when(profileClient.getProfile(RECIPIENT_ID)).thenReturn(buildProfileResponse(recipientProfile));
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(invocation -> {
            Conversation saved = invocation.getArgument(0);
            saved.setId(CONVERSATION_ID);
            return saved;
        });
        when(chatMessageMapper.toChatMessage(request))
                .thenReturn(ChatMessage.builder().message("hello").build());
        when(repository.save(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage saved = invocation.getArgument(0);
            saved.setId("message-1");
            return saved;
        });
        when(chatMessageMapper.toChatMessageResponse(any(ChatMessage.class)))
                .thenReturn(buildResponse("message-1"));

        // When
        ChatMessageResponse result = service.create(request);

        // Then
        assertThat(result.getId()).isEqualTo("message-1");
        assertThat(request.getConversationId()).isEqualTo(CONVERSATION_ID);
        ArgumentCaptor<Conversation> conversationCaptor = ArgumentCaptor.forClass(Conversation.class);
        verify(conversationRepository).save(conversationCaptor.capture());
        Conversation savedConversation = conversationCaptor.getValue();
        assertThat(savedConversation.getParticipantsHash()).isEqualTo("alice-bob");
        assertThat(savedConversation.getParticipants())
                .extracting(ParticipantInfo::getUserId)
                .containsExactly(USER_ID, RECIPIENT_ID);
        verify(conversationRepository).findByParticipantsHash("alice-bob");
        verify(profileClient, times(2)).getProfile(USER_ID);
        verify(profileClient).getProfile(RECIPIENT_ID);
        ArgumentCaptor<ChatMessageEvent> eventCaptor = ArgumentCaptor.forClass(ChatMessageEvent.class);
        verify(kafkaTemplate).send(eq("chat-topic"), eventCaptor.capture());
        assertThat(eventCaptor.getValue().getConversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(eventCaptor.getValue().getParticipants()).containsExactly(USER_ID, RECIPIENT_ID);
    }

    @Test
    @DisplayName("Tạo tin nhắn khi hội thoại trực tiếp đã tồn tại không tạo hội thoại mới")
    void create_existingDirectConversation_reusesConversation() throws JsonProcessingException {
        // Given
        ChatMessageRequest request = buildRequest("hello", null, RECIPIENT_ID);
        Conversation existing = buildConversation(CONVERSATION_ID, USER_ID, RECIPIENT_ID);
        ChatMessage mappedMessage = ChatMessage.builder()
                .conversationId(CONVERSATION_ID)
                .message("hello")
                .build();
        when(conversationRepository.findByParticipantsHash("alice-bob"))
                .thenReturn(Optional.of(existing));
        when(profileClient.getProfile(USER_ID)).thenReturn(
                buildProfileResponse(buildProfile(USER_ID, "alice-user")));
        when(chatMessageMapper.toChatMessage(request)).thenReturn(mappedMessage);
        when(repository.save(any(ChatMessage.class))).thenReturn(mappedMessage);
        when(chatMessageMapper.toChatMessageResponse(mappedMessage)).thenReturn(buildResponse("message-1"));

        // When
        ChatMessageResponse result = service.create(request);

        // Then
        assertThat(result.getId()).isEqualTo("message-1");
        assertThat(request.getConversationId()).isEqualTo(CONVERSATION_ID);
        verify(conversationRepository).findByParticipantsHash("alice-bob");
        verify(conversationRepository, never()).save(any(Conversation.class));
        verify(profileClient).getProfile(USER_ID);
        verify(profileClient, never()).getProfile(RECIPIENT_ID);
        verify(repository).save(mappedMessage);
        ArgumentCaptor<ChatMessageEvent> eventCaptor = ArgumentCaptor.forClass(ChatMessageEvent.class);
        verify(kafkaTemplate).send(eq("chat-topic"), eventCaptor.capture());
        assertThat(eventCaptor.getValue().getConversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(eventCaptor.getValue().getParticipants()).containsExactly(USER_ID, RECIPIENT_ID);
    }

    @Test
    @DisplayName("Tạo tin nhắn khi hồ sơ người gửi không tồn tại báo lỗi")
    void create_senderProfileMissing_throwsUncategorizedException() {
        // Given
        ChatMessageRequest request = buildRequest("hello", CONVERSATION_ID, null);
        when(conversationRepository.findById(CONVERSATION_ID))
                .thenReturn(Optional.of(buildConversation(CONVERSATION_ID, USER_ID, RECIPIENT_ID)));
        when(profileClient.getProfile(USER_ID)).thenReturn(null);

        // When
        // Then
        assertThatThrownBy(() -> service.create(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UNCATEGORIZED_EXCEPTION);
        verify(repository, never()).save(any(ChatMessage.class));
        verifyNoInteractions(chatMessageMapper, kafkaTemplate);
    }

    @Test
    @DisplayName("Tạo tin nhắn khi thiếu SecurityContext ném lỗi và không gọi phụ thuộc")
    void create_securityContextMissing_throwsNullPointerException() {
        // Given
        SecurityContextHolder.clearContext();

        // When
        // Then
        assertThatThrownBy(() -> service.create(buildRequest("hello", CONVERSATION_ID, null)))
                .isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(repository, chatMessageMapper, conversationRepository, profileClient, kafkaTemplate);
    }

    @Test
    @DisplayName("Tạo tin nhắn khi Authentication null ném lỗi và không gọi phụ thuộc")
    void create_authenticationMissing_throwsNullPointerException() {
        // Given
        SecurityContextHolder.getContext().setAuthentication(null);

        // When
        // Then
        assertThatThrownBy(() -> service.create(buildRequest("hello", CONVERSATION_ID, null)))
                .isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(repository, chatMessageMapper, conversationRepository, profileClient, kafkaTemplate);
    }

    private ChatMessageRequest buildRequest(String message, String conversationId, String recipientId) {
        return ChatMessageRequest.builder()
                .message(message)
                .conversationId(conversationId)
                .recipientId(recipientId)
                .build();
    }

    private Conversation buildConversation(String id, String... userIds) {
        return Conversation.builder()
                .id(id)
                .participants(List.of(userIds).stream()
                        .map(userId -> buildParticipant(userId, userId + "-username"))
                        .toList())
                .build();
    }

    private ParticipantInfo buildParticipant(String userId, String username) {
        return ParticipantInfo.builder()
                .userId(userId)
                .username(username)
                .firstName(userId + "-first")
                .lastName(userId + "-last")
                .avatarUrl(userId + "-avatar")
                .build();
    }

    private ChatMessage buildMessage(String id, String senderId) {
        return ChatMessage.builder()
                .id(id)
                .conversationId(CONVERSATION_ID)
                .message(id + "-content")
                .sender(buildParticipant(senderId, senderId + "-username"))
                .createdDate(Instant.parse("2026-01-01T00:00:00Z"))
                .build();
    }

    private ChatMessageResponse buildResponse(String id) {
        return ChatMessageResponse.builder()
                .id(id)
                .message(id + "-content")
                .conversationId(CONVERSATION_ID)
                .build();
    }

    private UserProfileResponse buildProfile(String userId, String username) {
        return UserProfileResponse.builder()
                .userId(userId)
                .username(username)
                .firstName(userId + "-first")
                .lastName(userId + "-last")
                .avatarUrl(userId + "-avatar")
                .build();
    }

    private ApiResponse<UserProfileResponse> buildProfileResponse(UserProfileResponse profile) {
        return ApiResponse.<UserProfileResponse>builder().result(profile).build();
    }
}
