package com.ntt.identity_service.service;

import com.ntt.identity_service.dto.request.PermissionRequest;
import com.ntt.identity_service.dto.response.PermissionResponse;
import com.ntt.identity_service.entity.Permission;
import com.ntt.identity_service.mapper.PermissionMapper;
import com.ntt.identity_service.repository.PermissionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class PermissionServiceTest {

    @Mock
    PermissionRepository permissionRepository;

    @Mock
    PermissionMapper permissionMapper;

    @InjectMocks
    PermissionService permissionService;

    @Mock
    PermissionRequest permissionRequest;

    @Test
    void create_validRequest_success() {
        // Given
        Permission permission = Permission.builder()
                .name("READ")
                .description(null)
                .build();
        PermissionResponse permissionResponse = PermissionResponse.builder()
                .name("READ")
                .build();
        when(permissionRepository.save(any())).thenReturn(permission);
        when(permissionMapper.toPermissionResponse(permission)).thenReturn(permissionResponse);

        // When
        PermissionResponse response = permissionService.create(permissionRequest);

        // Then
        assertThat(response.getName()).isEqualTo("READ");
    }

    @Test
    void create_success() {
        PermissionRequest request = new PermissionRequest();
        request.setName("CREATE_DATA");
        request.setDescription("Create data permission");

        Permission permission = new Permission();
        PermissionResponse expectedResponse = new PermissionResponse();

        when(permissionMapper.toPermission(request)).thenReturn(permission);
        when(permissionRepository.save(any())).thenReturn(permission);
        when(permissionMapper.toPermissionResponse(any())).thenReturn(expectedResponse);

        PermissionResponse response = permissionService.create(request);

        assertNotNull(response);
        verify(permissionRepository).save(any());
    }

    @Test
    void getAll_success() {
        when(permissionRepository.findAll()).thenReturn(List.of(new Permission()));
        when(permissionMapper.toPermissionResponse(any())).thenReturn(new PermissionResponse());

        List<PermissionResponse> responses = permissionService.getAll();

        assertFalse(responses.isEmpty());
        verify(permissionRepository).findAll();
    }

    @Test
    void delete_success() {
        doNothing().when(permissionRepository).deleteById(anyString());

        permissionService.delete("CREATE_DATA");

        verify(permissionRepository).deleteById("CREATE_DATA");
    }
}