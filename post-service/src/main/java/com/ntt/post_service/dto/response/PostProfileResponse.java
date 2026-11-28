package com.ntt.post_service.dto.response;


import com.ntt.common_lib.dto.FileResponse;
import com.ntt.common_lib.enums.PostAction;
import com.ntt.common_lib.enums.PostPrivacy;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PostProfileResponse {
    String postId;
    String userId;
    String avatarUrl;
    String name;
    String content;
    Instant createdAt;
    String username;
    PostPrivacy postPrivacy;

    boolean liked;
    Long likeCount;
    Long commentCount;
    boolean saved;
    boolean isRead = false;
    boolean isMine;
    List<FileResponse> files;
    List<PostAction> actions;
}
