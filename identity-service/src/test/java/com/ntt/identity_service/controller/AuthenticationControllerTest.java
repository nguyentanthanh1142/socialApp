package com.ntt.identity_service.controller;


import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntt.identity_service.dto.request.AuthenticationRequest;
import com.ntt.identity_service.dto.response.AuthenticationResponse;
import com.ntt.identity_service.service.AuthenticationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class AuthenticationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthenticationService authenticationService;

    private AuthenticationRequest request;
    private AuthenticationResponse authenticationResponse;

    @BeforeEach
    void initData() {
        request = AuthenticationRequest.builder()
                .username("thannt")
                .password("password123")
                .build();

        authenticationResponse = AuthenticationResponse.builder()
                .token("mock.jwt.token.string")
                .authenticated(true)
                .build();
    }

    @Test
    void authentication_validRequest_success() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        String content = mapper.writeValueAsString(request);

        Mockito.when(authenticationService.authenticated(ArgumentMatchers.any(AuthenticationRequest.class)))
                .thenReturn(authenticationResponse);

        mockMvc.perform(MockMvcRequestBuilders.post("/auth/token")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content(content))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("code").value(1000))
                .andExpect(MockMvcResultMatchers.jsonPath("result.token").value("mock.jwt.token.string"))
                .andExpect(MockMvcResultMatchers.jsonPath("result.authenticated").value(true));
    }
}
