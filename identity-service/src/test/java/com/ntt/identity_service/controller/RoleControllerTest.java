package com.ntt.identity_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.identity_service.dto.request.RoleRequest;
import com.ntt.identity_service.dto.response.RoleResponse;
import com.ntt.identity_service.service.RoleService;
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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class RoleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private RoleService roleService;

    private RoleResponse roleResponse;

    @BeforeEach
    void initData() {
        roleResponse = RoleResponse.builder()
                .name("ADMIN")
                .description("Administrator role")
                .build();
    }

    @Test
    @WithMockUser(username = "admin")
    void create_validRequest_success() throws Exception {
        RoleRequest request = RoleRequest.builder()
                .name("ADMIN")
                .description("Administrator role")
                .build();

        when(roleService.create(any(RoleRequest.class))).thenReturn(roleResponse);

        mockMvc.perform(post("/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000))
                .andExpect(jsonPath("result.name").value("ADMIN"));
    }

    @Test
    @WithMockUser(username = "admin")
    void getAll_validRequest_success() throws Exception {
        when(roleService.getAll()).thenReturn(List.of(roleResponse));

        mockMvc.perform(get("/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000))
                .andExpect(jsonPath("result[0].name").value("ADMIN"));
    }

    @Test
    @WithMockUser(username = "admin")
    void delete_validRole_success() throws Exception {
        doNothing().when(roleService).delete("ADMIN");

        mockMvc.perform(delete("/roles/{role}", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000));
    }
}