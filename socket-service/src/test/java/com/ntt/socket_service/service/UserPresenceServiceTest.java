package com.ntt.socket_service.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserPresenceServiceTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private SetOperations<String, String> setOperations;

    @Mock
    private HashOperations<String, Object, Object> hashOperations;

    @InjectMocks
    private UserPresenceService service;

    @Test
    @DisplayName("Đánh dấu trực tuyến khi kết nối đầu tiên được thêm")
    void handleUserConnect_firstSessionAdded_marksUserOnline() {
        // Given
        String userId = "user-1";
        String socketId = "socket-1";
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOperations);
        when(setOperations.add("user:sessions:user-1", socketId)).thenReturn(1L);
        when(setOperations.size("user:sessions:user-1")).thenReturn(1L);

        // When
        boolean result = service.handleUserConnect(userId, socketId);

        // Then
        assertThat(result).isTrue();
        verify(setOperations).add("user:sessions:user-1", socketId);
        verify(setOperations).size("user:sessions:user-1");
        verify(hashOperations).put("user:presence:status", userId, "ONLINE");
        verify(hashOperations).delete("user:presence:last_seen", userId);
    }

    @Test
    @DisplayName("Không thay đổi trạng thái khi kết nối không phải phiên đầu")
    void handleUserConnect_existingSessionsRemain_doesNotChangePresence() {
        // Given
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.add("user:sessions:user-1", "socket-2")).thenReturn(1L);
        when(setOperations.size("user:sessions:user-1")).thenReturn(2L);

        // When
        boolean result = service.handleUserConnect("user-1", "socket-2");

        // Then
        assertThat(result).isFalse();
        verify(setOperations).add("user:sessions:user-1", "socket-2");
        verify(setOperations).size("user:sessions:user-1");
        verify(hashOperations, never()).put("user:presence:status", "user-1", "ONLINE");
        verify(hashOperations, never()).delete("user:presence:last_seen", "user-1");
    }

    @Test
    @DisplayName("Không đổi trạng thái nếu Redis không thêm phiên mới")
    void handleUserConnect_sessionWasNotAdded_doesNotReadSetSizeOrChangePresence() {
        // Given
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.add("user:sessions:user-1", "socket-1")).thenReturn(0L);

        // When
        boolean result = service.handleUserConnect("user-1", "socket-1");

        // Then
        assertThat(result).isFalse();
        verify(setOperations).add("user:sessions:user-1", "socket-1");
        verify(setOperations, never()).size("user:sessions:user-1");
        verify(hashOperations, never()).put("user:presence:status", "user-1", "ONLINE");
    }

    @Test
    @DisplayName("Không đổi trạng thái khi Redis trả số phiên null")
    void handleUserConnect_redisReturnsNullAddedCount_doesNotChangePresence() {
        // Given
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.add("user:sessions:user-1", "socket-1")).thenReturn(null);

        // When
        boolean result = service.handleUserConnect("user-1", "socket-1");

        // Then
        assertThat(result).isFalse();
        verify(setOperations, never()).size("user:sessions:user-1");
        verify(hashOperations, never()).put("user:presence:status", "user-1", "ONLINE");
    }

    @Test
    @DisplayName("Đánh dấu ngoại tuyến và ghi thời điểm khi phiên cuối bị xóa")
    void handleUserDisconnect_lastSessionRemoved_marksUserOfflineAndRecordsLastSeen() {
        // Given
        String userId = "user-1";
        String socketId = "socket-1";
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOperations);
        when(setOperations.size("user:sessions:user-1")).thenReturn(0L);

        // When
        boolean result = service.handleUserDisconnect(userId, socketId);

        // Then
        assertThat(result).isTrue();
        verify(setOperations).remove("user:sessions:user-1", socketId);
        verify(setOperations).size("user:sessions:user-1");
        verify(hashOperations).put("user:presence:status", userId, "OFFLINE");
        ArgumentCaptor<Object> lastSeenCaptor = ArgumentCaptor.forClass(Object.class);
        verify(hashOperations).put(org.mockito.ArgumentMatchers.eq("user:presence:last_seen"),
                org.mockito.ArgumentMatchers.eq(userId), lastSeenCaptor.capture());
        assertThat(Instant.parse((String) lastSeenCaptor.getValue())).isNotNull();
    }

    @Test
    @DisplayName("Giữ trạng thái khi còn các phiên đang hoạt động")
    void handleUserDisconnect_remainingSessionsExist_doesNotMarkUserOffline() {
        // Given
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.size("user:sessions:user-1")).thenReturn(1L);

        // When
        boolean result = service.handleUserDisconnect("user-1", "socket-1");

        // Then
        assertThat(result).isFalse();
        verify(setOperations).remove("user:sessions:user-1", "socket-1");
        verify(setOperations).size("user:sessions:user-1");
        verify(hashOperations, never()).put("user:presence:status", "user-1", "OFFLINE");
        verify(hashOperations, never()).put(
                org.mockito.ArgumentMatchers.eq("user:presence:last_seen"),
                org.mockito.ArgumentMatchers.eq("user-1"),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("Không đánh dấu ngoại tuyến khi số phiên từ Redis là null")
    void handleUserDisconnect_redisReturnsNullSessionCount_doesNotMarkUserOffline() {
        // Given
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.size("user:sessions:user-1")).thenReturn(null);

        // When
        boolean result = service.handleUserDisconnect("user-1", "socket-1");

        // Then
        assertThat(result).isFalse();
        verify(setOperations).remove("user:sessions:user-1", "socket-1");
        verify(hashOperations, never()).put("user:presence:status", "user-1", "OFFLINE");
    }

    @Test
    @DisplayName("Trả về trạng thái ngoại tuyến mặc định khi Redis không có dữ liệu")
    void getUserPresence_missingPresence_usesOfflineDefaults() {
        // Given
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.get("user:presence:status", "user-1")).thenReturn(null);
        when(hashOperations.get("user:presence:last_seen", "user-1")).thenReturn(null);

        // When
        Map<String, Object> result = service.getUserPresence("user-1");

        // Then
        assertThat(result).containsEntry("userId", "user-1")
                .containsEntry("status", "OFFLINE")
                .containsEntry("lastSeen", "");
        verify(hashOperations).get("user:presence:status", "user-1");
        verify(hashOperations).get("user:presence:last_seen", "user-1");
    }

    @Test
    @DisplayName("Trả về trạng thái và thời điểm hiện diện đã lưu")
    void getUserPresence_presenceExists_returnsStoredValues() {
        // Given
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.get("user:presence:status", "user-1")).thenReturn("ONLINE");
        when(hashOperations.get("user:presence:last_seen", "user-1"))
                .thenReturn("2026-01-01T00:00:00Z");

        // When
        Map<String, Object> result = service.getUserPresence("user-1");

        // Then
        assertThat(result).containsEntry("userId", "user-1")
                .containsEntry("status", "ONLINE")
                .containsEntry("lastSeen", "2026-01-01T00:00:00Z");
    }

    @Test
    @DisplayName("Trả về danh sách hiện diện rỗng khi danh sách người dùng null hoặc rỗng")
    void getPresencesByUserIds_nullOrEmptyIds_returnsEmptyMapWithoutRedisCalls() {
        // Given
        List<String> nullUserIds = null;
        List<String> emptyUserIds = new ArrayList<>();

        // When
        Map<String, Map<String, Object>> nullResult = service.getPresencesByUserIds(nullUserIds);
        Map<String, Map<String, Object>> emptyResult = service.getPresencesByUserIds(emptyUserIds);

        // Then
        assertThat(nullResult).isEmpty();
        assertThat(emptyResult).isEmpty();
        verify(stringRedisTemplate, never()).opsForHash();
    }

    @Test
    @DisplayName("Trả về trạng thái của nhiều người dùng với giá trị mặc định")
    void getPresencesByUserIds_usersExist_returnsStoredAndDefaultValues() {
        // Given
        List<String> userIds = new ArrayList<>(List.of("user-1", "user-2"));
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.multiGet("user:presence:status", new ArrayList<>(userIds)))
                .thenReturn(new ArrayList<>(java.util.Arrays.asList("ONLINE", null)));
        when(hashOperations.multiGet("user:presence:last_seen", new ArrayList<>(userIds)))
                .thenReturn(new ArrayList<>(java.util.Arrays.asList("2026-01-01T00:00:00Z", null)));

        // When
        Map<String, Map<String, Object>> result = service.getPresencesByUserIds(userIds);

        // Then
        assertThat(result).hasSize(2)
                .containsEntry("user-1", Map.of(
                        "status", "ONLINE",
                        "lastSeen", "2026-01-01T00:00:00Z"))
                .containsEntry("user-2", Map.of("status", "OFFLINE", "lastSeen", ""));
        ArgumentCaptor<List<Object>> userIdsCaptor = ArgumentCaptor.forClass(List.class);
        verify(hashOperations, org.mockito.Mockito.times(2))
                .multiGet(org.mockito.ArgumentMatchers.anyString(), userIdsCaptor.capture());
        assertThat(userIdsCaptor.getAllValues()).containsExactly(
                new ArrayList<>(userIds), new ArrayList<>(userIds));
    }
}
