package com.ntt.common_lib.dto;


import com.ntt.common_lib.enums.EntityType;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EntityDTO {
    String id;
    EntityType type;
    String contentPreview;
    String thumbnailUrl;
}
