package com.ntt.post_service.dto.response;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Collections;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PostProfilePageResponse<T> {

    int currentPage;
    int totalPages;
    int pageSize;
    long totalElements;

    boolean hasNext;
    Double nextCheckpoint;
    @Builder.Default
    List<T> data = Collections.emptyList();
}
