package com.ntt.profile_service.entity;




import com.ntt.common_lib.constant.Gender;
import lombok.*;
import lombok.experimental.FieldDefaults;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.schema.Property;
import org.springframework.data.neo4j.core.support.UUIDStringGenerator;

import java.time.Instant;
import java.time.LocalDate;


@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Node("user_profile")
public class UserProfile {
    @Id
    String userId;

    String username;
    String firstName;
    String lastName;

    @Builder.Default
    String avatarUrl = "";
    @Builder.Default
    String coverUrl = "";
    String bio;

    String currentCity;
    String hometown;
    String country;

    String preferredTheme;
    LocalDate birthday;

    @Builder.Default
    int gender = Gender.UNKNOWN;

    @CreatedDate
    Instant createdAt;

    @LastModifiedDate
    Instant updatedAt;
}
