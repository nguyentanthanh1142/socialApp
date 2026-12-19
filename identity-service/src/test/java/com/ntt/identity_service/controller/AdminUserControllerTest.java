package com.ntt.identity_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.common_lib.dto.PageResponse;
import com.ntt.identity_service.dto.request.UserStatusUpdateRequest;
import com.ntt.identity_service.dto.response.UserResponse;
import com.ntt.identity_service.dto.response.UserStatsResponse;
import com.ntt.identity_service.enums.UserStatus;
import com.ntt.identity_service.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class AdminUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private UserService userService;

    private UserResponse userResponse;

    @BeforeEach
    void initData() {
        userResponse = UserResponse.builder()
                .id("u-100")
                .username("thannt")
                .email("thannt@example.com")
                .build();
    }

    @Test
    @WithMockUser(authorities = {"ROLE_ADMIN" ,"ROLE_SERVICE"})
    void getUsers_validRequest_success() throws Exception {
        PageResponse<UserResponse> pageResponse = PageResponse.<UserResponse>builder()
                .currentPage(1)
                .pageSize(10)
                .totalElements(1)
                .totalPages(1)
                .data(List.of(userResponse))
                .build();

        when(userService.getUsersPaginated(1, 10)).thenReturn(pageResponse);

        mockMvc.perform(get("/internal/admin/users")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000))
                .andExpect(jsonPath("result.data[0].id").value("u-100"));
    }

    @Test
    @WithMockUser(authorities = {"ROLE_ADMIN" ,"ROLE_SERVICE"})
    void getStats_validRequest_success() throws Exception {
        UserStatsResponse statsResponse = UserStatsResponse.builder().build();
        when(userService.getUserStats()).thenReturn(statsResponse);

        mockMvc.perform(get("/internal/admin/users/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000));
    }

    @Test
    @WithMockUser(authorities = {"ROLE_ADMIN" ,"ROLE_SERVICE"})
    void getUser_validId_success() throws Exception {
        when(userService.getUserByIdForAdmin("u-100")).thenReturn(userResponse);

        mockMvc.perform(get("/internal/admin/users/{userId}", "u-100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000))
                .andExpect(jsonPath("result.username").value("thannt"));
    }

    @Test
    @WithMockUser(authorities = {"ROLE_ADMIN" ,"ROLE_SERVICE"})
    void updateStatus_validRequest_success() throws Exception {
        UserStatusUpdateRequest request = UserStatusUpdateRequest.builder()
                .status(UserStatus.BANNED) //
                .build();

        when(userService.updateUserStatus(eq("u-100"), any(UserStatusUpdateRequest.class)))
                .thenReturn(userResponse);

        mockMvc.perform(patch("/internal/admin/users/{userId}/status", "u-100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000))
                .andExpect(jsonPath("result.id").value("u-100"));
    }
}