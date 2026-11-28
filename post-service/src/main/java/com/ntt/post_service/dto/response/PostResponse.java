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
public class PostResponse {
    String id;
    String userId;
    String username;
    String content;
    String created;
    Instant createDate;
    Instant modifiedDate;
    List<FileResponse> files;
    List<String> topics;

    boolean deleted;
    Instant deletedAt;

    boolean isLiked;
    boolean isSaved;
    PostPrivacy privacy;
    long likeCount;
    List<PostAction> actions;
}
