package com.ntt.identity_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.identity_service.dto.request.PermissionRequest;
import com.ntt.identity_service.dto.response.PermissionResponse;
import com.ntt.identity_service.service.PermissionService;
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
public class PermissionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private PermissionService permissionService;

    private PermissionResponse permissionResponse;

    @BeforeEach
    void initData() {
        permissionResponse = PermissionResponse.builder()
                .name("CREATE_POST")
                .description("Create post permission")
                .build();
    }

    @Test
    @WithMockUser(username = "admin")
    void create_validRequest_success() throws Exception {
        PermissionRequest request = PermissionRequest.builder()
                .name("CREATE_POST")
                .description("Create post permission")
                .build();

        when(permissionService.create(any(PermissionRequest.class))).thenReturn(permissionResponse);

        mockMvc.perform(post("/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000))
                .andExpect(jsonPath("result.name").value("CREATE_POST"));
    }

    @Test
    @WithMockUser(username = "admin")
    void getAll_validRequest_success() throws Exception {
        when(permissionService.getAll()).thenReturn(List.of(permissionResponse));

        mockMvc.perform(get("/permissions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000))
                .andExpect(jsonPath("result[0].name").value("CREATE_POST"));
    }

    @Test
    @WithMockUser(username = "admin")
    void delete_validName_success() throws Exception {
        doNothing().when(permissionService).delete("CREATE_POST");

        mockMvc.perform(delete("/permissions/{permission}", "CREATE_POST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("code").value(1000));
    }
}