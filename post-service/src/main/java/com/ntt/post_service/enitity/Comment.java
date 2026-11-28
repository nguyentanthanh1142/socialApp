package com.ntt.post_service.enitity;

import com.ntt.post_service.enums.MediaType;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.MongoId;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(value="comment")
@FieldDefaults(level = AccessLevel.PRIVATE)
@CompoundIndexes({
        @CompoundIndex(def = "{'postId': 1, 'createDate': -1}", name = "idx_post_created_date"),
        @CompoundIndex(def = "{'parentId': 1, 'createDate': 1}", name = "idx_parent_created_date")
})
public class Comment {
    @MongoId
    String id;

    String postId;
    String userId;
    String content;

    String parentId;

    Instant createDate;
    Instant modifiedDate;

    String mediaUrl;
    MediaType mediaType;

    @Builder.Default
    Set<String> likes = new HashSet<>();

    @Builder.Default
    long likeCount = 0L;

}
