package com.ntt.identity_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;

import java.util.List;
import java.util.Optional;

import com.ntt.common_lib.exception.AppException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import com.ntt.identity_service.dto.request.UserCreationRequest;
import com.ntt.identity_service.entity.User;
import com.ntt.identity_service.repository.UserRepository;

@SpringBootTest
@ActiveProfiles("test")
public class UserServiceTest {

    @Autowired
    private UserService userService;

    @MockBean
    private UserRepository userRepository;

    private UserCreationRequest request;
    private User user;

    @BeforeEach
    void initData() {
        request = UserCreationRequest.builder()
                .username("daylaclone2")
                .password("daylaclone1")
                .email("daylaclone2@example.com")
                .build();

        user = User.builder()
                .id("cf3034564871")
                .username("daylaclone2")
                .email("daylaclone2@example.com")
                .build();
    }

    @Test
    void createUser_validRequest_success() {
        Mockito.when(userRepository.existsByUsername(anyString())).thenReturn(false);
        Mockito.when(userRepository.save(any())).thenReturn(user);

        var response = userService.createUser(request);

        assertThat(response.getId()).isEqualTo("cf3034564871");
        assertThat(response.getUsername()).isEqualTo("daylaclone2");
    }

    @Test
    void createUser_userExisted_fail() {
        Mockito.when(userRepository.existsByUsername(anyString())).thenReturn(false);
        Mockito.when(userRepository.save(any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("User already exists"));

        assertThatThrownBy(() -> userService.createUser(request))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode().getCode())
                .isEqualTo(10301);
    }

    @Test
    @WithMockUser(username = "daylaclone2")
    void getMyInfo_valid_success() {
        Mockito.when(userRepository.findByUsername(anyString())).thenReturn(Optional.of(user));

        var response = userService.getMyInfo();

        assertThat(response.getUsername()).isEqualTo("daylaclone2");
        assertThat(response.getId()).isEqualTo("cf3034564871");
    }

    @Test
    @WithMockUser(username = "daylaclone2")
    void getMyInfo_indValid_fail() {
        Mockito.when(userRepository.findByUsername(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getMyInfo())
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode().getCode())
                .isEqualTo(10300);
    }

    @Test
    void seedUser_validRequest_success() {
        // Given
        Mockito.when(userRepository.save(any())).thenReturn(user);

        // When
        var response = userService.seedUser(request);

        // Then
        assertThat(response.getId()).isEqualTo("cf3034564871");
        assertThat(response.getUsername()).isEqualTo("daylaclone2");
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getUsers_adminRole_success() {
        // Given
        Mockito.when(userRepository.findAll()).thenReturn(List.of(user));

        // When
        var responses = userService.getUsers();

        // Then
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getUsername()).isEqualTo("daylaclone2");
    }
}