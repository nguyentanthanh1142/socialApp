package com.ntt.profile_service.cache;


import com.ntt.common_lib.cache.UserProfileCache;
import com.ntt.common_lib.dto.UserProfileDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class UserProfileCacheImpl implements UserProfileCache {

    private final RedisTemplate<String, Object> userProfileRedisTemplate;
    private static final String USER_PROFILE_KEY_PREFIX = "user:profile:";

    public UserProfileCacheImpl(RedisTemplate<String, Object> userProfileRedisTemplate) {
        this.userProfileRedisTemplate = userProfileRedisTemplate;
    }
    @Override
    public UserProfileDTO getUserProfile(String userId) {
        if(userId != null)
        {
            String key = USER_PROFILE_KEY_PREFIX + userId;
            try {
                Object object = userProfileRedisTemplate.opsForValue().get(key);
                if (object instanceof UserProfileDTO) {
                    return (UserProfileDTO) object;
                }
            } catch(Exception ex)
            {
                log.error("Failed to get user profile from Redis for userId={}", userId, ex);
            }
        }
        return null;
    }

    @Override
    public void putUserProfile(UserProfileDTO userProfile) {
        userProfileRedisTemplate.opsForValue().set("user:profile:" + userProfile.getUserId(), userProfile);
        log.info("Put user profile into Redis: userId={}, name={}", userProfile.getUserId(), userProfile.getFullName());
    }
}
