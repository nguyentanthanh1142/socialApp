package com.ntt.post_service.dto.response;

import com.ntt.post_service.enums.MediaType;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CommentResponse {
    String id;
    String postId;

    String userId;
    String username;
    String userAvatar;
    String displayName;

    String content;
    String parentId;

    String mediaUrl;
    MediaType mediaType;

    Set<String> likes;
    long likeCount;
    long replyCount;

    Instant createDate;
    Instant modifiedDate;
}
