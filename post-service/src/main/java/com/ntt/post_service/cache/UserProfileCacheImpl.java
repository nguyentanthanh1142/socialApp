package com.ntt.post_service.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.common_lib.cache.UserProfileCache;
import com.ntt.common_lib.dto.UserProfileDTO;
import com.ntt.post_service.dto.response.UserProfileResponse;
import com.ntt.post_service.repository.httpclient.ProfileClient;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserProfileCacheImpl implements UserProfileCache {

    ObjectMapper objectMapper;
    ProfileClient profileClient;

    RedisTemplate<String, Object> userProfileRedisTemplate;

    private static final String USER_PROFILE_KEY = "user:profile:";
    private static final String USER_NAME_KEY = "user:username:";
    private static final Duration TTL = Duration.ofMinutes(30);

    @Override
    public UserProfileDTO getUserProfile(String userId) {
        return getFromCacheOrLoad(userId);
    }

    @Override
    public void putUserProfile(UserProfileDTO userProfile) {
        userProfileRedisTemplate.opsForValue().set(USER_PROFILE_KEY + userProfile.getUserId(), userProfile, TTL);
        log.info("Put user profile into Redis: userId={}, name={}", userProfile.getUserId(), userProfile.getUsername());
    }

    private UserProfileDTO getFromCacheOrLoad(String userId) {
        String key = USER_PROFILE_KEY + userId;
        Object profileCache = userProfileRedisTemplate.opsForValue().get(key);

        if (profileCache != null) {
            if (profileCache instanceof UserProfileDTO dto) {
                return dto;
            } else if (profileCache instanceof Map) {
                return objectMapper.convertValue(profileCache, UserProfileDTO.class);
            }
        }
        try {
            UserProfileResponse profile = profileClient.getProfile(userId).getResult();
            if (profile == null) return null;

            UserProfileDTO userProfileDTO = UserProfileDTO.builder()
                    .userId(profile.getUserId())
                    .firstName(profile.getFirstName())
                    .lastName(profile.getLastName())
                    .username(profile.getUsername())
                    .fullName(profile.getUsername())
                    .avatarUrl(profile.getAvatarUrl())
                    .build();

            userProfileRedisTemplate.opsForValue().set(key, userProfileDTO, TTL);
            return userProfileDTO;
        } catch (Exception e) {
            log.error("Failed to load user profile for userId={}", userId, e);
            return null;
        }
    }

    public UserProfileDTO getUserProfileByUsername(String username) {
        String nameKey = USER_NAME_KEY + username;
        Object cachedUserId = userProfileRedisTemplate.opsForValue().get(nameKey);

        if (cachedUserId != null) {
            String userId = cachedUserId.toString();
            return getUserProfile(userId); // Tận dụng lại hàm chuẩn ở trên
        }

        try {
            UserProfileResponse response = profileClient.getProfileByUsername(username).getResult();
            if (response == null) return null;

            UserProfileDTO dto = UserProfileDTO.builder()
                    .userId(response.getUserId())
                    .firstName(response.getFirstName())
                    .lastName(response.getLastName())
                    .username(response.getUsername())
                    .fullName(response.getUsername())
                    .avatarUrl(response.getAvatarUrl())
                    .build();

            userProfileRedisTemplate.opsForValue().set(USER_NAME_KEY + username, dto.getUserId(), TTL);
            userProfileRedisTemplate.opsForValue().set(USER_PROFILE_KEY + dto.getUserId(), dto, TTL);

            return dto;
        } catch (Exception e) {
            log.error("Failed to load profile for username={}", username, e);
            return null;
        }
    }
}