package com.ntt.relation_service.service;

import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.common_lib.exception.AppException;
import com.ntt.common_web.exception.CommonErrorCode;
import com.ntt.relation_service.dto.request.RelationRequest;
import com.ntt.relation_service.dto.response.RelationResponse;
import com.ntt.relation_service.dto.response.UserProfileResponse;
import com.ntt.relation_service.entity.ParticipantInfo;
import com.ntt.relation_service.entity.Relation;
import com.ntt.relation_service.enums.RelationStatus;
import com.ntt.relation_service.enums.RelationType;
import com.ntt.relation_service.exception.RelationErrorCode;
import com.ntt.relation_service.mapper.RelationMapper;
import com.ntt.relation_service.repository.RelationRepository;
import com.ntt.relation_service.repository.htppclient.ProfileClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RelationServiceTest {

    private static final String CURRENT_USER_ID = "user1";
    private static final String TARGET_USER_ID = "user2";
    private static final String RELATION_ID = "relationId";
    private static final String PARTICIPANTS_HASH = "user1-user2";

    @Mock
    private RelationMapper relationMapper;

    @Mock
    private RelationRepository relationRepository;

    @Mock
    private ProfileClient profileClient;

    @InjectMocks
    private RelationService relationService;

    @Captor
    private ArgumentCaptor<Relation> relationCaptor;

    private RelationRequest relationRequest;
    private Relation relation;
    private RelationResponse relationResponse;

    @BeforeEach
    void setUp() {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn(CURRENT_USER_ID);

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);

        relationRequest = buildRelationRequest(List.of(TARGET_USER_ID));
        relation = buildRelation(CURRENT_USER_ID, TARGET_USER_ID, RelationStatus.PENDING);
        relationResponse = buildRelationResponse(RelationStatus.PENDING);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Tạo quan hệ thành công khi request hợp lệ và chưa tồn tại quan hệ")
    void createRelation_validRequest_returnsRelationResponse() {
        // Given
        ApiResponse<List<UserProfileResponse>> profilesResponse = ApiResponse.<List<UserProfileResponse>>builder()
                .result(List.of(
                        buildUserProfile(CURRENT_USER_ID, "user1", "Nguyen", "A"),
                        buildUserProfile(TARGET_USER_ID, "user2", "Tran", "B")
                ))
                .build();

        when(profileClient.getProfiles(List.of(CURRENT_USER_ID, TARGET_USER_ID))).thenReturn(profilesResponse);
        when(relationRepository.findByParticipantsHash(PARTICIPANTS_HASH)).thenReturn(Optional.empty());
        when(relationRepository.save(any(Relation.class))).thenReturn(relation);
        when(relationMapper.toRelationResponse(relation)).thenReturn(relationResponse);

        // When
        RelationResponse result = relationService.createRelation(relationRequest, RelationStatus.PENDING);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(RELATION_ID);
        assertThat(result.getStatus()).isEqualTo(RelationStatus.PENDING);
        assertThat(result.getType()).isEqualTo(RelationType.FRIEND);
        assertThat(result.getParticipantsHash()).isEqualTo(PARTICIPANTS_HASH);

        verify(relationRepository).save(relationCaptor.capture());
        Relation saved = relationCaptor.getValue();
        assertThat(saved.getOwnerId()).isEqualTo(CURRENT_USER_ID);
        assertThat(saved.getParticipantsHash()).isEqualTo(PARTICIPANTS_HASH);
        assertThat(saved.getStatus()).isEqualTo(RelationStatus.PENDING);
    }

    @Test
    @DisplayName("Ném AppException INVALID_REQUEST khi targetId trùng với user hiện tại")
    void createRelation_sameUserId_throwsInvalidRequest() {
        // Given
        relationRequest = buildRelationRequest(List.of(CURRENT_USER_ID));

        // When
        var thrown = assertThatThrownBy(
                () -> relationService.createRelation(relationRequest, RelationStatus.PENDING));

        // Then
        thrown.isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.INVALID_REQUEST);
        verify(profileClient, never()).getProfiles(any());
        verify(relationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Ném AppException ALREADY_FRIENDS khi quan hệ đã ở trạng thái ACCEPTED")
    void createRelation_existingAcceptedRelation_throwsAlreadyFriends() {
        // Given
        Relation acceptedRelation = buildRelation(CURRENT_USER_ID, TARGET_USER_ID, RelationStatus.ACCEPTED);
        ApiResponse<List<UserProfileResponse>> profilesResponse = ApiResponse.<List<UserProfileResponse>>builder()
                .result(List.of(
                        buildUserProfile(CURRENT_USER_ID, "user1", "Nguyen", "A"),
                        buildUserProfile(TARGET_USER_ID, "user2", "Tran", "B")
                ))
                .build();

        when(profileClient.getProfiles(List.of(CURRENT_USER_ID, TARGET_USER_ID))).thenReturn(profilesResponse);
        when(relationRepository.findByParticipantsHash(PARTICIPANTS_HASH)).thenReturn(Optional.of(acceptedRelation));

        // When
        var thrown = assertThatThrownBy(
                () -> relationService.createRelation(relationRequest, RelationStatus.PENDING));

        // Then
        thrown.isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(RelationErrorCode.ALREADY_FRIENDS);
        verify(relationRepository, never()).save(any());
    }

    private RelationRequest buildRelationRequest(List<String> participantIds) {
        return RelationRequest.builder()
                .participantIds(participantIds)
                .build();
    }

    private UserProfileResponse buildUserProfile(String userId, String username, String firstName, String lastName) {
        return UserProfileResponse.builder()
                .userId(userId)
                .username(username)
                .firstName(firstName)
                .lastName(lastName)
                .avatarUrl("https://example.com/" + userId + ".png")
                .build();
    }

    private Relation buildRelation(String ownerId, String otherUserId, RelationStatus status) {
        Instant now = Instant.now();
        return Relation.builder()
                .id(RELATION_ID)
                .ownerId(ownerId)
                .status(status)
                .type(RelationType.FRIEND)
                .participantsHash(PARTICIPANTS_HASH)
                .participants(List.of(
                        ParticipantInfo.builder().userId(ownerId).build(),
                        ParticipantInfo.builder().userId(otherUserId).build()
                ))
                .createdDate(now)
                .modifiedDate(now)
                .build();
    }

    private RelationResponse buildRelationResponse(RelationStatus status) {
        return RelationResponse.builder()
                .id(RELATION_ID)
                .status(status)
                .type(RelationType.FRIEND)
                .participantsHash(PARTICIPANTS_HASH)
                .participants(List.of())
                .build();
    }
}