package com.ntt.profile_service.service;

import com.ntt.common_lib.dto.FileResponse;
import com.ntt.common_lib.enums.FileOwnerType;
import com.ntt.common_lib.event.UserProfileUpdatedEvent;
import com.ntt.common_lib.event.chat.UserAvatarUpdatedEvent;
import com.ntt.profile_service.cache.UserProfileCacheImpl;
import com.ntt.profile_service.dto.request.*;
import com.ntt.profile_service.dto.response.PublicUserProfileResponse;
import com.ntt.profile_service.dto.response.UserProfileResponse;
import com.ntt.profile_service.entity.UserProfile;
import com.ntt.profile_service.exception.AppException;
import com.ntt.profile_service.exception.ErrorCode;
import com.ntt.profile_service.mapper.PublicUserProfileMapper;
import com.ntt.profile_service.mapper.UserProfileMapper;
import com.ntt.profile_service.repository.UserProfileRespository;
import com.ntt.profile_service.repository.httpclient.FileClient;
import com.ntt.profile_service.repository.httpclient.IdentityClient;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserProfileServiceTest {

    @InjectMocks
    private UserProfileService userProfileService;

    @Mock
    private UserProfileRespository userProfileRepository;

    @Mock
    private PublicUserProfileMapper publicUserProfileMapper;

    @Mock
    private UserProfileMapper userProfileMapper;

    @Mock
    private FileClient fileClient;

    @Mock
    private UserProfileCacheImpl userProfileCache;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private IdentityClient identityClient;

    private Authentication authentication;
    private SecurityContext securityContext;

    @BeforeEach
    void setUp() {
        authentication = mock(Authentication.class);
        securityContext = mock(SecurityContext.class);
        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("createProfile_validRequest_createsProfile")
    void createProfile_validRequest_createsProfile() {
        // Given
        ProfileCreationRequest request = buildProfileCreationRequest();
        UserProfile userProfile = buildUserProfile();
        UserProfileResponse expectedResponse = buildUserProfileResponse();

        when(userProfileMapper.toUserProfile(request)).thenReturn(userProfile);
        when(userProfileRepository.save(userProfile)).thenReturn(userProfile);
        when(userProfileMapper.toUserProfileResponse(userProfile)).thenReturn(expectedResponse);

        // When
        UserProfileResponse actualResponse = userProfileService.createProfile(request);

        // Then
        assertThat(actualResponse).isEqualTo(expectedResponse);
        verify(userProfileCache).putUserProfile(any());
    }

    @Test
    @DisplayName("getMyProfile_authenticatedUser_returnsProfile")
    void getMyProfile_authenticatedUser_returnsProfile() {
        // Given
        String userId = "test-user-id";
        UserProfile userProfile = buildUserProfile();
        UserProfileResponse expectedResponse = buildUserProfileResponse();

        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(userId);
        when(userProfileRepository.findByUserId(userId)).thenReturn(Optional.of(userProfile));
        when(userProfileMapper.toUserProfileResponse(userProfile)).thenReturn(expectedResponse);

        // When
        UserProfileResponse actualResponse = userProfileService.getMyProfile();

        // Then
        assertThat(actualResponse).isEqualTo(expectedResponse);
    }

    @Test
    @DisplayName("getMyProfile_profileNotFound_throwsException")
    void getMyProfile_profileNotFound_throwsException() {
        // Given
        String userId = "test-user-id";

        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(userId);
        when(userProfileRepository.findByUserId(userId)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> userProfileService.getMyProfile())
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PROFILE_NOT_FOUND);
    }

    // Additional tests for other methods...

    private ProfileCreationRequest buildProfileCreationRequest() {
        return ProfileCreationRequest.builder()
                .username("testuser")
                .firstName("Test")
                .lastName("User")
                .build();
    }

    private UserProfile buildUserProfile() {
        return UserProfile.builder()
                .userId("test-user-id")
                .username("testuser")
                .firstName("Test")
                .lastName("User")
                .build();
    }

    private UserProfileResponse buildUserProfileResponse() {
        return UserProfileResponse.builder()
                .userId("test-user-id")
                .username("testuser")
                .firstName("Test")
                .lastName("User")
                .build();
    }
}
