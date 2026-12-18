package com.ntt.chat_service.service;

import com.ntt.chat_service.dto.repuest.ConversationRequest;
import com.ntt.chat_service.dto.response.ConversationResponse;
import com.ntt.chat_service.dto.response.UserProfileResponse;
import com.ntt.chat_service.entity.Conversation;
import com.ntt.chat_service.entity.ParticipantInfo;
import com.ntt.chat_service.exception.ChatErrorCode;
import com.ntt.chat_service.mapper.ConversationMapper;
import com.ntt.chat_service.repository.ConversationRepository;
import com.ntt.chat_service.repository.htppclient.ProfileClient;
import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.common_lib.exception.AppException;
import com.ntt.common_web.exception.CommonErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversationServiceTest {
    private static final String USER_ID = "alice";
    private static final String PARTICIPANT_ID = "bob";

    @Mock
    private ProfileClient profileClient;
    @Mock
    private ConversationRepository conversationRepository;
    @Mock
    private ConversationMapper conversationMapper;
    @Mock
    private Authentication authentication;

    @InjectMocks
    private ConversationService service;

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
    @DisplayName("Lấy danh sách hội thoại của tôi trả về hội thoại đã ánh xạ")
    void myConversations_userHasConversations_returnsMappedResponses() {
        // Given
        Conversation first = buildConversation("conversation-1", USER_ID, PARTICIPANT_ID);
        Conversation second = buildConversation("conversation-2", USER_ID, "carol");
        ConversationResponse firstResponse = buildResponse(first, USER_ID, PARTICIPANT_ID);
        ConversationResponse secondResponse = buildResponse(second, USER_ID, "carol");
        when(conversationRepository.findAllByParticipantIdsContains(USER_ID))
                .thenReturn(List.of(first, second));
        when(conversationMapper.toConversationResponse(first)).thenReturn(firstResponse);
        when(conversationMapper.toConversationResponse(second)).thenReturn(secondResponse);

        // When
        List<ConversationResponse> result = service.myConversations();

        // Then
        assertThat(result).containsExactly(firstResponse, secondResponse);
        assertThat(firstResponse.getConversationName()).isEqualTo(PARTICIPANT_ID + "-username");
        assertThat(firstResponse.getConversationAvatar()).isEqualTo(PARTICIPANT_ID + "-avatar");
        verify(conversationRepository).findAllByParticipantIdsContains(USER_ID);
        verify(conversationMapper).toConversationResponse(first);
        verify(conversationMapper).toConversationResponse(second);
    }

    @Test
    @DisplayName("Lấy danh sách hội thoại khi chưa có hội thoại trả về danh sách rỗng")
    void myConversations_userHasNoConversations_returnsEmptyList() {
        // Given
        when(conversationRepository.findAllByParticipantIdsContains(USER_ID)).thenReturn(List.of());

        // When
        List<ConversationResponse> result = service.myConversations();

        // Then
        assertThat(result).isEmpty();
        verify(conversationRepository).findAllByParticipantIdsContains(USER_ID);
        verifyNoInteractions(profileClient, conversationMapper);
    }

    @Test
    @DisplayName("Lấy danh sách hội thoại khi thiếu SecurityContext ném lỗi")
    void myConversations_securityContextMissing_throwsNullPointerException() {
        // Given
        SecurityContextHolder.clearContext();

        // When
        // Then
        assertThatThrownBy(() -> service.myConversations())
                .isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(profileClient, conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Lấy danh sách hội thoại khi Authentication null ném lỗi")
    void myConversations_authenticationMissing_throwsNullPointerException() {
        // Given
        SecurityContextHolder.getContext().setAuthentication(null);

        // When
        // Then
        assertThatThrownBy(() -> service.myConversations())
                .isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(profileClient, conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Tìm hội thoại có sẵn trả về tên và ảnh của người còn lại")
    void getOrCreateConservation_existingConversation_returnsMappedConversation() {
        // Given
        ConversationRequest request = buildRequest("DIRECT", PARTICIPANT_ID);
        Conversation existing = buildConversation("conversation-1", USER_ID, PARTICIPANT_ID);
        ConversationResponse response = buildResponse(existing, USER_ID, PARTICIPANT_ID);
        when(profileClient.getProfile(USER_ID)).thenReturn(buildProfileResponse(buildProfile(USER_ID)));
        when(profileClient.getProfile(PARTICIPANT_ID))
                .thenReturn(buildProfileResponse(buildProfile(PARTICIPANT_ID)));
        when(conversationRepository.findByParticipantsHash("alice-bob")).thenReturn(Optional.of(existing));
        when(conversationMapper.toConversationResponse(existing)).thenReturn(response);

        // When
        ConversationResponse result = service.getOrCreateConservation(request);

        // Then
        assertThat(result).isSameAs(response);
        assertThat(result.getConversationName()).isEqualTo(PARTICIPANT_ID + "-username");
        assertThat(result.getConversationAvatar()).isEqualTo(PARTICIPANT_ID + "-avatar");
        verify(profileClient).getProfile(USER_ID);
        verify(profileClient).getProfile(PARTICIPANT_ID);
        verify(conversationRepository).findByParticipantsHash("alice-bob");
        verify(conversationRepository, never()).save(any(Conversation.class));
        verify(conversationMapper).toConversationResponse(existing);
    }

    @Test
    @DisplayName("Tạo hội thoại khi chưa có cuộc trò chuyện lưu đúng hash và thành viên")
    void getOrCreateConservation_conversationMissing_savesSortedParticipants() {
        // Given
        ConversationRequest request = buildRequest("DIRECT", PARTICIPANT_ID);
        UserProfileResponse userProfile = buildProfile(USER_ID);
        UserProfileResponse participantProfile = buildProfile(PARTICIPANT_ID);
        ConversationResponse mappedResponse = buildResponse(
                buildConversation("conversation-1", USER_ID, PARTICIPANT_ID), USER_ID, PARTICIPANT_ID);
        when(profileClient.getProfile(USER_ID)).thenReturn(buildProfileResponse(userProfile));
        when(profileClient.getProfile(PARTICIPANT_ID)).thenReturn(buildProfileResponse(participantProfile));
        when(conversationRepository.findByParticipantsHash("alice-bob")).thenReturn(Optional.empty());
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(invocation -> {
            Conversation saved = invocation.getArgument(0);
            saved.setId("conversation-1");
            return saved;
        });
        when(conversationMapper.toConversationResponse(any(Conversation.class))).thenReturn(mappedResponse);

        // When
        ConversationResponse result = service.getOrCreateConservation(request);

        // Then
        assertThat(result).isSameAs(mappedResponse);
        ArgumentCaptor<Conversation> conversationCaptor = ArgumentCaptor.forClass(Conversation.class);
        verify(conversationRepository).save(conversationCaptor.capture());
        Conversation saved = conversationCaptor.getValue();
        assertThat(saved.getParticipantsHash()).isEqualTo("alice-bob");
        assertThat(saved.getType()).isEqualTo("DIRECT");
        assertThat(saved.getParticipants())
                .extracting(ParticipantInfo::getUserId)
                .containsExactly(USER_ID, PARTICIPANT_ID);
        assertThat(saved.getCreatedDate()).isNotNull();
        assertThat(saved.getModifiedDate()).isNotNull();
        assertThat(saved.getParticipants().get(0).getUsername()).isEqualTo(USER_ID + "-username");
        assertThat(saved.getParticipants().get(1).getUsername()).isEqualTo(PARTICIPANT_ID + "-username");
        verify(conversationRepository).findByParticipantsHash("alice-bob");
        verify(conversationMapper).toConversationResponse(saved);
    }

    @Test
    @DisplayName("Tìm hoặc tạo hội thoại khi request null báo yêu cầu không hợp lệ")
    void getOrCreateConservation_requestNull_throwsInvalidRequest() {
        // Given
        ConversationRequest request = null;

        // When
        // Then
        assertThatThrownBy(() -> service.getOrCreateConservation(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.INVALID_REQUEST);
        verifyNoInteractions(profileClient, conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Tìm hoặc tạo hội thoại khi danh sách thành viên null báo yêu cầu không hợp lệ")
    void getOrCreateConservation_participantIdsNull_throwsInvalidRequest() {
        // Given
        ConversationRequest request = ConversationRequest.builder().type("DIRECT").participantIds(null).build();

        // When
        // Then
        assertThatThrownBy(() -> service.getOrCreateConservation(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.INVALID_REQUEST);
        verifyNoInteractions(profileClient, conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Tìm hoặc tạo hội thoại khi danh sách thành viên rỗng báo yêu cầu không hợp lệ")
    void getOrCreateConservation_participantIdsEmpty_throwsInvalidRequest() {
        // Given
        ConversationRequest request = buildRequest("DIRECT");

        // When
        // Then
        assertThatThrownBy(() -> service.getOrCreateConservation(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.INVALID_REQUEST);
        verifyNoInteractions(profileClient, conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Tìm hoặc tạo hội thoại khi thành viên đầu tiên null báo yêu cầu không hợp lệ")
    void getOrCreateConservation_firstParticipantNull_throwsInvalidRequest() {
        // Given
        ConversationRequest request = ConversationRequest.builder()
                .type("DIRECT")
                .participantIds(Collections.singletonList(null))
                .build();

        // When
        // Then
        assertThatThrownBy(() -> service.getOrCreateConservation(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.INVALID_REQUEST);
        verifyNoInteractions(profileClient, conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Tìm hoặc tạo hội thoại khi thành viên đầu tiên trống báo yêu cầu không hợp lệ")
    void getOrCreateConservation_firstParticipantBlank_throwsInvalidRequest() {
        // Given
        ConversationRequest request = buildRequest("DIRECT", "  ");

        // When
        // Then
        assertThatThrownBy(() -> service.getOrCreateConservation(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.INVALID_REQUEST);
        verifyNoInteractions(profileClient, conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Tìm hoặc tạo hội thoại khi thiếu một hồ sơ báo người dùng không tồn tại")
    void getOrCreateConservation_profileMissing_throwsUserNotExisted() {
        // Given
        ConversationRequest request = buildRequest("DIRECT", PARTICIPANT_ID);
        when(profileClient.getProfile(USER_ID)).thenReturn(null);
        when(profileClient.getProfile(PARTICIPANT_ID))
                .thenReturn(buildProfileResponse(buildProfile(PARTICIPANT_ID)));

        // When
        // Then
        assertThatThrownBy(() -> service.getOrCreateConservation(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ChatErrorCode.USER_NOT_EXISTED);
        verifyNoInteractions(conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Tìm hoặc tạo hội thoại khi hồ sơ thành viên không tồn tại báo lỗi")
    void getOrCreateConservation_participantProfileMissing_throwsUserNotExisted() {
        // Given
        ConversationRequest request = buildRequest("DIRECT", PARTICIPANT_ID);
        when(profileClient.getProfile(USER_ID)).thenReturn(buildProfileResponse(buildProfile(USER_ID)));
        when(profileClient.getProfile(PARTICIPANT_ID)).thenReturn(null);

        // When
        // Then
        assertThatThrownBy(() -> service.getOrCreateConservation(request))
                .isExactlyInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ChatErrorCode.USER_NOT_EXISTED);
        verifyNoInteractions(conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Tạo hội thoại gọi đúng luồng tìm hoặc tạo")
    void createConservation_validRequest_delegatesToGetOrCreate() {
        // Given
        ConversationRequest request = buildRequest("DIRECT", PARTICIPANT_ID);
        Conversation existing = buildConversation("conversation-1", USER_ID, PARTICIPANT_ID);
        ConversationResponse response = buildResponse(existing, USER_ID, PARTICIPANT_ID);
        when(profileClient.getProfile(USER_ID)).thenReturn(buildProfileResponse(buildProfile(USER_ID)));
        when(profileClient.getProfile(PARTICIPANT_ID))
                .thenReturn(buildProfileResponse(buildProfile(PARTICIPANT_ID)));
        when(conversationRepository.findByParticipantsHash("alice-bob")).thenReturn(Optional.of(existing));
        when(conversationMapper.toConversationResponse(existing)).thenReturn(response);

        // When
        ConversationResponse result = service.createConservation(request);

        // Then
        assertThat(result).isSameAs(response);
        verify(profileClient).getProfile(USER_ID);
        verify(profileClient).getProfile(PARTICIPANT_ID);
        verify(conversationRepository).findByParticipantsHash("alice-bob");
        verify(conversationMapper).toConversationResponse(existing);
    }

    @Test
    @DisplayName("Tìm hoặc tạo hội thoại khi thiếu SecurityContext ném lỗi")
    void getOrCreateConservation_securityContextMissing_throwsNullPointerException() {
        // Given
        SecurityContextHolder.clearContext();

        // When
        // Then
        assertThatThrownBy(() -> service.getOrCreateConservation(buildRequest("DIRECT", PARTICIPANT_ID)))
                .isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(profileClient, conversationRepository, conversationMapper);
    }

    @Test
    @DisplayName("Tìm hoặc tạo hội thoại khi Authentication null ném lỗi")
    void getOrCreateConservation_authenticationMissing_throwsNullPointerException() {
        // Given
        SecurityContextHolder.getContext().setAuthentication(null);

        // When
        // Then
        assertThatThrownBy(() -> service.getOrCreateConservation(buildRequest("DIRECT", PARTICIPANT_ID)))
                .isExactlyInstanceOf(NullPointerException.class);
        verifyNoInteractions(profileClient, conversationRepository, conversationMapper);
    }

    private ConversationRequest buildRequest(String type, String... participantIds) {
        return ConversationRequest.builder()
                .type(type)
                .participantIds(List.of(participantIds))
                .build();
    }

    private Conversation buildConversation(String id, String... userIds) {
        return Conversation.builder()
                .id(id)
                .participantsHash("alice-bob")
                .type("DIRECT")
                .participants(List.of(userIds).stream()
                        .map(userId -> buildParticipant(userId))
                        .toList())
                .build();
    }

    private ParticipantInfo buildParticipant(String userId) {
        return ParticipantInfo.builder()
                .userId(userId)
                .username(userId + "-username")
                .firstName(userId + "-first")
                .lastName(userId + "-last")
                .avatarUrl(userId + "-avatar")
                .build();
    }

    private ConversationResponse buildResponse(Conversation conversation, String... userIds) {
        return ConversationResponse.builder()
                .id(conversation.getId())
                .participants(List.of(userIds).stream().map(this::buildParticipant).toList())
                .build();
    }

    private UserProfileResponse buildProfile(String userId) {
        return UserProfileResponse.builder()
                .userId(userId)
                .username(userId + "-username")
                .firstName(userId + "-first")
                .lastName(userId + "-last")
                .avatarUrl(userId + "-avatar")
                .build();
    }

    private ApiResponse<UserProfileResponse> buildProfileResponse(UserProfileResponse profile) {
        return ApiResponse.<UserProfileResponse>builder().result(profile).build();
    }
}
