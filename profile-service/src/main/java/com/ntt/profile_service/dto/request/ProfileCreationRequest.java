package com.ntt.profile_service.dto.request;


import com.ntt.common_lib.constant.Gender;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ProfileCreationRequest {

    String userId;
    String lastname;
    String firstname;
    LocalDate birthday;
    String city;
    String email;
    String username;
    String avatar;
    @Builder.Default
    int gender = Gender.UNKNOWN;
}
