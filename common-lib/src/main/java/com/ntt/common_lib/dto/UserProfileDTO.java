package com.ntt.common_lib.dto;

import com.ntt.common_lib.constant.Gender;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UserProfileDTO {
    String userId;
    String username;
    String fullName;
    String firstName;
    String lastName;
    String avatarUrl;
    @Builder.Default
    int gender = Gender.UNKNOWN;
}
