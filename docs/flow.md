# Social App Data Flows

## Overview

This document explains the key data flows in the social-app microservices system, focusing on feed updates, real-time messaging, Neo4j usage, and Redis caching strategies.

---

## (a) Feed Update Flow - Đăng bài mới và cập nhật feed bạn bè

### Bước 1: Tạo bài viết (Post Creation)

**1.1 Client gửi request**
```
POST /api/v1/post/posts
Headers: Authorization: Bearer {jwt}
Body: { content, files, privacy }
```

**1.2 API Gateway routes to post-service**
- Gateway validates JWT token via identity-service
- Forwards request to `http://post-service:8080/post/posts`

**1.3 Post-service xử lý**
- Validates request
- Uploads files to Cloudinary via file-service (if any)
- Saves post to MongoDB collection `posts`
- Generates `PostCreatedEvent` với:
  - postId
  - userId (author)
  - content
  - files
  - createdAt
  - privacy (PUBLIC/FRIENDS/PRIVATE)

**1.4 Post-service publish Kafka event**
```java
kafkaTemplate.send("post-created", PostCreatedEvent);
```
- Topic: `post-created`
- Partition: Default (round-robin)
- Key: null

---

### Bước 2: Feed-service nhận event và cập nhật feed

**2.1 Kafka Listener trong Feed-service**
```java
@KafkaListener(topics = "post-created", groupId = "feed-service")
public void handlePostCreated(PostCreatedEvent event)
```
- Consumer group: `feed-service`
- Offset management: Auto-commit (default)

**2.2 Feed-service lấy thông tin author từ cache**
```java
UserProfileDTO author = userProfileCache.getAuthor(event.getUserId());
```
- Cache key: `user:profile:{userId}`
- Nếu cache miss → gọi profile-service qua Feign client
- Cache hit → trả về ngay lập tức

**2.3 Feed-service cache bài viết**
```java
CachedPostDTO cachedPostDTO = CachedPostDTO.builder()
    .id(event.getPostId())
    .createdAt(event.getCreatedAt())
    .files(event.getFiles())
    .content(event.getContent())
    .postsOwnerType(PostOwnerType.USER)
    .ownerId(event.getUserId())
    .author(author)
    .privacy(event.getPrivacy())
    .build();

redisTemplate.opsForValue().set("cached_post:" + postId, cachedPostDTO); // không đặt TTL ở đường sự kiện Kafka
```
- Cache key: `cached_post:{postId}`
- TTL: không có khi ghi từ sự kiện `post-created`/`post-updated`; 30 phút khi nạp lại từ post-service lúc cache miss (`PostCacheService.getPost`)
- Data type: JSON object (CachedPostDTO)

**2.4 Feed-service lấy danh sách bạn bè**
```java
List<String> friends = relationClient.getFollowers(userId).getResult(); // endpoint tên cũ /followers, thực chất trả về bạn bè
```
- Gọi relation-service qua Feign
- relation-service query MongoDB:
  ```java
  relationRepository.findAllByParticipantIdsContainsAndStatus(userId, ACCEPTED)
  ```
- Trả về list userId của những người đã kết bạn (ACCEPTED status)

**2.5 Feed-service push bài viết vào feed của từng user**
```java
for (String friendId : targetUsers) {
    String feedKey = "feed:zset:" + friendId;
    double score = cachedPostDTO.getCreatedAt().toEpochMilli();
    
    redisTemplate.opsForZSet().add(feedKey, postId, score);
    
    // Giới hạn feed size = 1000 bài
    long size = redisTemplate.opsForZSet().zCard(feedKey);
    if (size > 1000) {
        redisTemplate.opsForZSet().removeRange(feedKey, 0, size - 1000 - 1);
    }
}
```

**Logic phân phối theo privacy:**
- **PUBLIC**: Push vào feed của author + tất cả bạn bè (quan hệ ACCEPTED)
- **FRIENDS**: Push vào feed của author + tất cả bạn bè (quan hệ ACCEPTED)
- **PRIVATE**: Chỉ push vào feed của author
- Khi đọc feed, bài PRIVATE của người khác bị lọc ra (chỉ chủ bài thấy)

**Redis Data Structure:**
- Key: `feed:zset:{userId}`
- Type: Sorted Set (ZSet)
- Member: postId (string)
- Score: createdAt timestamp (milliseconds)
- Max size: 1000 posts per user
- No TTL (persistent until manually removed)

---

### Bước 3: Client đọc feed

**3.1 Client request feed**
```
GET /api/v1/feed/my-feeds?checkpoint={timestamp}&size=20
```

**3.2 Feed-service đọc từ Redis**
```java
Set<ZSetOperations.TypedTuple<String>> postTuples = redisTemplate.opsForZSet()
    .reverseRangeByScoreWithScores(feedKey, Double.NEGATIVE_INFINITY, checkpoint, 0, size);
```
- Sử dụng checkpoint-based pagination
- Reverse range (mới nhất trước)
- Score-based querying (timestamp)

**3.3 Feed-service lấy detail bài viết**
```java
List<CachedPostDTO> posts = postIds.stream()
    .map(postCacheService::getPost)
    .filter(Objects::nonNull)
    .toList();
```
- Cache key: `cached_post:{postId}`
- Nếu cache miss → gọi post-service qua Feign
- Cache hit → trả về ngay lập tức

**3.4 Feed-service filter theo privacy**
```java
.filter(post -> {
    if (post.getPrivacy() == PRIVATE) {
        return post.getOwnerId().equals(currentUserId);
    }
    return true;
})
```

**3.5 Feed-service tính like count**
```java
Long likeCount = redisTemplate.opsForSet().size("post:likes:" + postId);
Boolean isLiked = redisTemplate.opsForSet().isMember("post:likes:" + postId, userId);
```

**3.6 Update checkpoint**
```java
double newCheckpoint = minScore - 1;
redisTemplate.opsForValue().set("feed:checkpoint:" + userId, String.valueOf(newCheckpoint));
```

---

### Bước 4: Xử lý update/delete bài viết

**Post Updated Event:**
```java
@KafkaListener(topics = "post-updated")
public void handlePostUpdated(PostUpdatedEvent event) {
    // Update cache bài viết
    feedCache.updateCachedPost(cachedPostDTO);
    
    // Nếu privacy đổi thành PRIVATE → remove khỏi feed của bạn bè
    if (privacy == PRIVATE) {
        for (String friendId : friends) {
            redisTemplate.opsForZSet().remove("feed:zset:" + friendId, postId);
        }
    }
}
```

**Post Deleted Event:**
```java
@KafkaListener(topics = "post-deleted")
public void handlePostDeleted(PostDeletedEvent event) {
    // Xóa cache bài viết
    redisTemplate.delete("cached_post:" + postId);
    
    // Xóa khỏi feed của author + bạn bè
    for (String targetUser : targetUsers) {
        redisTemplate.opsForZSet().remove("feed:zset:" + targetUser, postId);
    }
}
```

---

## (b) Real-time Messaging Flow - Gửi tin nhắn qua chat-service và socket-service

### Bước 1: Client gửi tin nhắn

**1.1 Client gửi request**
```
POST /api/v1/chat/messages
Headers: Authorization: Bearer {jwt}
Body: { 
    conversationId: "optional", 
    recipientId: "optional", 
    message: "Hello" 
}
```

**1.2 API Gateway routes to chat-service**
- Gateway validates JWT
- Forwards to `http://chat-service:8080/chat/messages`

---

### Bước 2: Chat-service xử lý tin nhắn

**2.1 Chat-service xác định conversation**
```java
if (conversationId != null) {
    conversation = conversationRepository.findById(conversationId);
} else if (recipientId != null) {
    String participantsHash = generateParticipantsHash(userId, recipientId);
    conversation = conversationRepository.findByParticipantsHash(participantsHash)
        .orElseGet(() -> createNewDirectConversation(userId, recipientId));
}
```
- Nếu có conversationId → tìm existing conversation
- Nếu chỉ có recipientId → tìm hoặc tạo mới direct conversation
- participantsHash format: `userId1-userId2` (sorted alphabetically)

**2.2 Chat-service lưu tin nhắn vào MongoDB**
```java
ChatMessage chatMessage = ChatMessage.builder()
    .conversationId(conversation.getId())
    .sender(senderInfo)
    .message(request.getMessage())
    .createdDate(Instant.now())
    .build();

chatMessage = repository.save(chatMessage);
```
- Collection: `chat_messages`
- Index: conversationId, createdDate

**2.3 Chat-service tạo Kafka event**
```java
ChatMessagePayload payload = ChatMessagePayload.builder()
    .id(chatMessage.getId())
    .createdDate(chatMessage.getCreatedDate())
    .content(chatMessage.getMessage())
    .type(ChatMessageType.TEXT)
    .sender(UserInfo.builder()
        .id(userInfo.getUserId())
        .name(userInfo.getUsername())
        .avatarUrl(userInfo.getAvatar())
        .build())
    .build();

ChatMessageEvent event = ChatMessageEvent.builder()
    .conversationId(conversation.getId())
    .participants(participantIds) // List of all participant userIds
    .payload(payload)
    .build();

kafkaTemplate.send("chat-topic", event);
```
- Topic: `chat-topic`
- Payload: message content + sender info
- Participants: list userId của tất cả người trong conversation

---

### Bước 3: Socket-service nhận Kafka event

**3.1 Kafka Listener trong Socket-service**
```java
@KafkaListener(
    topics = "chat-topic",
    groupId = "socket-service-chat-group"
)
public void handleMessage(ChatMessageEvent event) {
    chatMessageSocketService.sendMessage(event);
}
```
- Consumer group: `socket-service-chat-group`
- Mỗi instance của socket-service sẽ nhận event

---

### Bước 4: Socket-service gửi qua WebSocket

**4.1 Socket-service lookup WebSocket sessions**
```java
List<WebSocketSession> sessions = webSocketSessionRepository
    .findAllByUserIdIn(event.getParticipants());
```
- Query MongoDB collection `websocket_sessions`
- Filter by userId in participants list
- Trả về sessions của những user đang online

**4.2 Socket-service gửi message qua Socket.IO**
```java
sessions.forEach(session -> {
    UUID socketId = UUID.fromString(session.getSocketSessionId());
    SocketIOClient client = socketIOServer.getClient(socketId);
    
    if (client != null && client.isChannelOpen()) {
        boolean isMe = session.getUserId().equals(event.getPayload().getSender().getId());
        event.getPayload().setMe(isMe);
        
        String payload = objectMapper.writeValueAsString(event);
        client.sendEvent("chat_message", payload);
    }
});
```
- Socket.IO event name: `chat_message`
- Payload: JSON string of ChatMessageEvent
- `isMe` flag để frontend biết tin nhắn của mình hay người khác

**4.3 Nếu user offline**
```java
if (sessions.isEmpty()) {
    log.info("User {} is offline, skipping realtime push");
    return;
}
```
- Message vẫn được lưu trong MongoDB
- User sẽ nhận khi online và fetch conversation history

---

### Bước 5: Client nhận tin nhắn real-time

**5.1 Client kết nối WebSocket**
```javascript
const socket = io('ws://localhost:8888/socket.io/', {
    auth: { token: jwt }
});

socket.on('chat_message', (data) => {
    const event = JSON.parse(data);
    // Hiển thị tin nhắn trong UI
    displayMessage(event.payload);
});
```

**5.2 Client fetch history (khi cần)**
```
GET /api/v1/chat/messages?conversationId={id}
```
- Chat-service query MongoDB by conversationId
- Trả về list messages sorted by createdDate DESC

---

## (c) Neo4j Usage - Lưu trữ và Query

### Database: Neo4j 5.20-community

### Entity: UserProfile

**Node Label:** `user_profile`

**Properties:**
```java
@Node("user_profile")
public class UserProfile {
    @Id @GeneratedValue(generatorClass = UUIDStringGenerator.class)
    String id;                    // Neo4j internal ID
    
    @Property("userId")
    String userId;                // External user ID (from identity-service)
    
    String username;              // Unique username
    String firstName;
    String lastName;
    String avatarUrl;
    String coverUrl;
    String bio;
    String currentCity;
    String hometown;
    String country;
    String preferredTheme;
    LocalDate birthday;
    
    @CreatedDate
    Instant createdAt;
    
    @LastModifiedDate
    Instant updatedAt;
}
```

---

### Repository Methods (Spring Data Neo4j)

**UserProfileRespository:**
```java
@Repository
public interface UserProfileRespository extends Neo4jRepository<UserProfile, String> {
    
    // Tìm theo userId (external ID từ identity-service)
    Optional<UserProfile> findByUserId(String userId);
    
    // Tìm theo username (unique)
    Optional<UserProfile> findByUsername(String username);
    
    // Search theo username pattern (LIKE)
    List<UserProfile> findAllByUsernameLike(String username);
    
    // Lấy top 20 user ở cùng thành phố
    List<UserProfile> findTop20ByCurrentCity(String city);
    
    // Batch lookup theo list userIds
    List<UserProfile> findByUserIdIn(List<String> userIds);
}
```

---

### Query Patterns

**1. Get my profile:**
```java
UserProfile profile = userProfileRepository.findByUserId(userId)
    .orElseThrow(() -> PROFILE_NOT_FOUND);
```
- Index on: `userId` property
- Use case: User view/edit profile

**2. Search users by username:**
```java
List<UserProfile> results = userProfileRepository.findAllByUsernameLike(keyword);
```
- Pattern: `keyword%` (starts with)
- Use case: User search feature

**3. Get popular users in same city:**
```java
List<UserProfile> popular = userProfileRepository.findTop20ByCurrentCity(myCity);
```
- Use case: Friend suggestions
- Limit: 20 results

**4. Batch lookup for feed:**
```java
List<UserProfile> profiles = userProfileRepository.findByUserIdIn(userIds);
```
- Use case: Feed-service cần author info cho nhiều bài viết
- Optimized for batch queries

---

### Neo4j vs MongoDB Decision

**Neo4j cho UserProfile vì:**
- Schema flexibility (properties có thể thêm/bớt)
- Native graph queries (cho future social graph features)
- Fast lookup by indexed properties
- Good for relationship-based queries (friends)

**MongoDB cho Relation vì:**
- Document structure phù hợp cho complex nested data
- Flexible schema cho các loại relation khác nhau
- Better cho high-volume write operations
- Aggregation queries cho friend suggestions

---

### Future Graph Queries (Potential)

Nếu muốn implement social graph features trong Neo4j:

**Create relationships:**
```cypher
MATCH (u1:user_profile {userId: $userId1})
MATCH (u2:user_profile {userId: $userId2})
CREATE (u1)-[:FRIENDS {since: datetime()}]->(u2)
```

**Find friends of friends:**
```cypher
MATCH (me:user_profile {userId: $userId})-[:FRIENDS]-(friend)-[:FRIENDS]-(fof)
WHERE fof.userId <> $userId
RETURN fof
LIMIT 20
```

**Find shortest path:**
```cypher
MATCH path = shortestPath(
    (u1:user_profile {userId: $userId1})-[*]-(u2:user_profile {userId: $userId2})
)
RETURN path
```

---

## (d) Redis Cache - Usage, TTL, và Invalidation

### Redis Configuration

**Instance:** Redis 7.2-alpine
**Port:** 6379
**Persistence:** None (in-memory only)
**Max memory:** Not configured (uses container limits)

---

### Cache Keys and TTL

#### 1. Feed Service Cache

**Post Cache:**
- **Key:** `cached_post:{postId}`
- **Type:** String (JSON)
- **Value:** CachedPostDTO object
- **TTL:** không có khi ghi từ sự kiện Kafka; 30 phút khi nạp lại từ post-service lúc cache miss
- **Invalidate:** 
  - Khi post deleted → delete key
  - Khi post updated → overwrite value
  - Key được nạp lại do cache miss sẽ tự hết hạn sau 30 phút

**User Profile Cache:**
- **Key:** `user:profile:{userId}`
- **Type:** String (JSON)
- **Value:** UserProfileDTO object
- **TTL:** 30 phút
- **Invalidate:**
  - Khi user update profile → overwrite value
  - Auto expire sau 30 phút

**Feed ZSet (User's timeline):**
- **Key:** `feed:zset:{userId}`
- **Type:** Sorted Set (ZSet)
- **Members:** postId strings
- **Scores:** createdAt timestamp (milliseconds)
- **TTL:** None (persistent)
- **Max size:** 1000 posts per user
- **Invalidate:**
  - Khi post deleted → remove member from ZSet
  - Khi post privacy change to PRIVATE → remove from friends' ZSet
  - Manual trim khi size > 1000

**Feed Read Tracking:**
- **Key:** `feed:read:{userId}`
- **Type:** Set
- **Members:** postIds đã đọc
- **TTL:** 7 ngày
- **Invalidate:** Auto expire sau 7 ngày

**Feed Checkpoint (Pagination):**
- **Key:** `feed:checkpoint:{userId}`
- **Type:** String
- **Value:** Timestamp checkpoint
- **TTL:** None
- **Invalidate:** Overwrite khi user fetch feed

**Post Likes:**
- **Key:** `post:likes:{postId}`
- **Type:** Set
- **Members:** userIds who liked
- **TTL:** None
- **Invalidate:** 
  - Khi user like → add member
  - Khi user unlike → remove member
  - Khi post deleted → delete key

---

#### 2. Profile Service Cache

**User Profile Cache:**
- **Key:** `user:profile:{userId}`
- **Type:** String (JSON)
- **Value:** UserProfileDTO object
- **TTL:** None (in current implementation)
- **Invalidate:**
  - Khi user update profile → overwrite value
  - Khi avatar updated → overwrite value

---

#### 3. Identity Service Cache

**Email Verification Token:**
- **Key:** `verify:token:{token}`
- **Type:** String
- **Value:** userId
- **TTL:** 15 phút
- **Invalidate:** 
  - Khi user verify email → delete key
  - Auto expire sau 15 phút

- **Key:** `verify:user:{userId}`
- **Type:** String
- **Value:** token
- **TTL:** 15 phút
- **Invalidate:** Same as above

**Resend Verification Cooldown:**
- **Key:** `resend_cooldown:{email}`
- **Type:** String
- **Value:** timestamp
- **TTL:** 60 giây
- **Invalidate:** Auto expire sau 60 giây

---

### Cache Invalidation Strategies

#### 1. Write-Through Cache

**Pattern:** Write to cache immediately when data changes

**Example - Profile update:**
```java
@Transactional
public UserProfileResponse updateMyProfile(UpdateProfileRequest request) {
    // 1. Update Neo4j
    userProfile = userProfileRepository.save(userProfile);
    
    // 2. Sync to Redis immediately
    syncUserProfileToCache(userProfile);
    
    return response;
}

private void syncUserProfileToCache(UserProfile userProfile) {
    UserProfileDTO dto = UserProfileDTO.builder()
        .userId(userProfile.getUserId())
        .name(userProfile.getUsername())
        .avatarUrl(userProfile.getAvatarUrl())
        .build();
    
    userProfileCache.putUserProfile(dto);
}
```

**Pros:** Cache luôn đồng bộ với database
**Cons:** Write latency tăng thêm

---

#### 2. Cache-Aside (Lazy Loading)

**Pattern:** Load cache on demand, update on write

**Example - Post cache:**
```java
public CachedPostDTO getPost(String postId) {
    // 1. Try cache first
    CachedPostDTO cached = redisTemplate.opsForValue().get("cached_post:" + postId);
    if (cached != null) {
        return cached;
    }
    
    // 2. Cache miss → load from database
    PostResponse post = postClient.getPost(postId).getResult();
    
    // 3. Populate cache
    CachedPostDTO dto = buildCachedPostDTO(post);
    redisTemplate.opsForValue().set("cached_post:" + postId, dto, TTL_30_MIN);
    
    return dto;
}
```

**Pros:** Cache chỉ chứa data được truy cập
**Cons:** First request slow (cache miss)

---

#### 3. Event-Driven Invalidation

**Pattern:** Use Kafka events to invalidate/update cache across services

**Example - Post update:**
```java
// Post-service publishes event
kafkaTemplate.send("post-updated", PostUpdatedEvent);

// Feed-service listens and updates cache
@KafkaListener(topics = "post-updated")
public void handlePostUpdated(PostUpdatedEvent event) {
    // Update post cache
    feedCache.updateCachedPost(cachedPostDTO);
    
    // If privacy changed to PRIVATE, remove from friends' feeds
    if (privacy == PRIVATE) {
        for (String friendId : friends) {
            redisTemplate.opsForZSet().remove("feed:zset:" + friendId, postId);
        }
    }
}
```

**Pros:** Decoupled services, eventual consistency
**Cons:** Event delivery delay, need retry logic

---

#### 4. TTL-Based Expiration

**Pattern:** Let Redis auto-expire keys

**Example - Verification tokens:**
```java
// Set with TTL
redisTemplate.opsForValue().set("verify:token:" + token, userId, Duration.ofMinutes(15));

// Delete after use
redisTemplate.delete("verify:token:" + token);
```

**Pros:** Automatic cleanup, no manual invalidation needed
**Cons:** Stale data possible if TTL too long

---

#### 5. Manual Invalidation

**Pattern:** Explicitly delete keys when data changes

**Example - Post deletion:**
```java
@KafkaListener(topics = "post-deleted")
public void handlePostDeleted(PostDeletedEvent event) {
    // Delete post cache
    redisTemplate.delete("cached_post:" + postId);
    
    // Remove from all feeds
    for (String targetUser : targetUsers) {
        redisTemplate.opsForZSet().remove("feed:zset:" + targetUser, postId);
    }
    
    // Delete likes
    redisTemplate.delete("post:likes:" + postId);
}
```

**Pros:** Immediate consistency
**Cons:** Need to track all cache keys

---

### Cache Size Management

**Feed ZSet Trimming:**
```java
long size = redisTemplate.opsForZSet().zCard(feedKey);
if (size > MAX_FEED_SIZE) {
    redisTemplate.opsForZSet().removeRange(feedKey, 0, size - MAX_FEED_SIZE - 1);
}
```
- Giữ tối đa 1000 bài per user
- Remove oldest posts (lowest score)

**Redis Memory Considerations:**
- Feed ZSet không có TTL → có thể grow unbounded
- Solution: Implement periodic cleanup job
- Alternative: Add TTL to feed keys (e.g., 30 days)

---

### Cache Hit/Miss Monitoring

**Logging:**
```java
CachedPostDTO cached = redisTemplate.opsForValue().get(key);
if (cached != null) {
    log.info("Cache HIT for post: {}", postId);
} else {
    log.info("Cache MISS for post: {}, loading from DB", postId);
}
```

**Metrics to track:**
- Cache hit rate per key type
- Average latency for cache vs DB queries
- Memory usage per key pattern
- Eviction rate (if maxmemory configured)

---

### Best Practices

1. **Set appropriate TTL:**
   - Short TTL (5-15 min): Verification tokens, cooldowns
   - Medium TTL (30 min): User profiles, posts
   - Long TTL (7 days): Read tracking
   - No TTL: Feeds, likes (manage manually)

2. **Use appropriate data structures:**
   - String: Single objects (profiles, posts)
   - ZSet: Ranked/sorted data (feeds)
   - Set: Unique collections (likes, read posts)
   - Hash: Multi-field objects (if needed)

3. **Handle cache failures gracefully:**
   - Fallback to database if Redis down
   - Log cache errors
   - Circuit breaker pattern for Redis calls

4. **Monitor and alert:**
   - Redis memory usage
   - Cache hit rates
   - Connection pool exhaustion
   - Slow operations

---

## Summary

### Feed Update Flow
1. Post-service saves to MongoDB + publishes `post-created` to Kafka
2. Feed-service listens, caches post (no TTL on the event path), fetches friends
3. Feed-service pushes postId to friends' Redis ZSet feeds
4. Clients read from Redis ZSet with checkpoint-based pagination
5. Update/delete events trigger cache/feed updates via Kafka

### Real-time Messaging Flow
1. Chat-service saves message to MongoDB + publishes `chat-topic` event
2. Socket-service listens, looks up online WebSocket sessions
3. Socket-service sends message via Socket.IO to connected clients
4. Offline users fetch history when they reconnect

### Neo4j Usage
- Stores user profiles as `user_profile` nodes
- Indexed properties: userId, username, currentCity
- Queries: findByUserId, findByUsername, search, batch lookup
- Future: Can add relationships for social graph features

### Redis Cache
- **Post cache:** `cached_post:{id}` (no TTL when written from Kafka events; 30min TTL when reloaded on cache miss)
- **Profile cache:** `user:profile:{id}` (30min TTL)
- **Feed ZSet:** `feed:zset:{id}` (no TTL, max 1000)
- **Likes:** `post:likes:{id}` (no TTL)
- **Verification:** `verify:token:{token}` (15min TTL)
- **Invalidation:** Write-through, event-driven, TTL, manual delete
