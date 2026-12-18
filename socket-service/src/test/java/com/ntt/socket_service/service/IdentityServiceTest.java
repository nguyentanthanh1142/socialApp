package com.ntt.socket_service.service;

import com.ntt.common_lib.dto.ApiResponse;
import com.ntt.socket_service.dto.request.IntrospectRequest;
import com.ntt.socket_service.dto.response.IntrospectResponse;
import com.ntt.socket_service.repository.httpclient.IndentityClient;
import feign.FeignException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdentityServiceTest {

    @Mock
    private IndentityClient indentityClient;

    @InjectMocks
    private IdentityService service;

    @Test
    @DisplayName("Trả về kết quả introspect từ identity service")
    void introspect_validRequest_returnsIdentityResponse() {
        // Given
        IntrospectRequest request = buildRequest("valid-token");
        IntrospectResponse expectedResponse = IntrospectResponse.builder()
                .valid(true)
                .userId("user-1")
                .build();
        ApiResponse<IntrospectResponse> apiResponse = mock(ApiResponse.class);
        when(indentityClient.authenticationResponseApiResponse(request)).thenReturn(apiResponse);
        when(apiResponse.getResult()).thenReturn(expectedResponse);

        // When
        IntrospectResponse result = service.introspect(request);

        // Then
        assertThat(result).isSameAs(expectedResponse);
        verify(indentityClient).authenticationResponseApiResponse(request);
        verify(apiResponse).getResult();
    }

    @Test
    @DisplayName("Trả về kết quả không hợp lệ khi identity service báo lỗi")
    void introspect_identityClientThrowsFeignException_returnsInvalidResponse() {
        // Given
        IntrospectRequest request = buildRequest("invalid-token");
        FeignException failure = mock(FeignException.class);
        when(failure.getMessage()).thenReturn("identity service unavailable");
        when(indentityClient.authenticationResponseApiResponse(request)).thenThrow(failure);

        // When
        IntrospectResponse result = service.introspect(request);

        // Then
        assertThat(result.isValid()).isFalse();
        assertThat(result.getUserId()).isNull();
        verify(indentityClient).authenticationResponseApiResponse(request);
    }

    @Test
    @DisplayName("Chuyển tiếp request null đến identity service")
    void introspect_nullRequest_delegatesToIdentityClient() {
        // Given
        IntrospectRequest request = null;
        ApiResponse<IntrospectResponse> apiResponse = mock(ApiResponse.class);
        when(indentityClient.authenticationResponseApiResponse(request)).thenReturn(apiResponse);
        when(apiResponse.getResult()).thenReturn(null);

        // When
        IntrospectResponse result = service.introspect(request);

        // Then
        assertThat(result).isNull();
        verify(indentityClient).authenticationResponseApiResponse(request);
        verify(apiResponse).getResult();
    }

    @Test
    @DisplayName("Báo lỗi khi identity service trả về response null")
    void introspect_identityClientReturnsNullResponse_throwsNullPointerException() {
        // Given
        IntrospectRequest request = buildRequest("valid-token");
        when(indentityClient.authenticationResponseApiResponse(request)).thenReturn(null);

        // When / Then
        assertThatThrownBy(() -> service.introspect(request))
                .isExactlyInstanceOf(NullPointerException.class);
        verify(indentityClient).authenticationResponseApiResponse(request);
    }

    private IntrospectRequest buildRequest(String token) {
        return IntrospectRequest.builder()
                .token(token)
                .build();
    }
}
