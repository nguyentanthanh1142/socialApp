package com.ntt.identity_service.service;

import com.ntt.identity_service.dto.request.RoleRequest;
import com.ntt.identity_service.dto.response.RoleResponse;
import com.ntt.identity_service.entity.Permission;
import com.ntt.identity_service.entity.Role;
import com.ntt.identity_service.mapper.RoleMapper;
import com.ntt.identity_service.repository.PermissionRepository;
import com.ntt.identity_service.repository.RoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    @Mock
    RoleRepository roleRepository;

    @Mock
    PermissionRepository permissionRepository;

    @Mock
    RoleMapper roleMapper;

    @InjectMocks
    RoleService roleService;

    @Mock
    RoleRequest roleRequest;

    @Test
    void create_validRequest_success() {
        // Given
        Role role = Role.builder()
                .name("Admin")
                .permissions(Set.of())
                .build();
        RoleResponse roleResponse = RoleResponse.builder()
                .name("Admin")
                .build();
        when(roleMapper.toRole(roleRequest)).thenReturn(role);
        when(roleRepository.save(any())).thenReturn(role);
        when(roleMapper.toRoleResponse(role)).thenReturn(roleResponse);

        // When
        RoleResponse response = roleService.create(roleRequest);

        // Then
        assertThat(response.getName()).isEqualTo("Admin");
    }

    @Test
    void getAll_success() {
        when(roleRepository.findAll()).thenReturn(List.of(new Role()));
        when(roleMapper.toRoleResponse(any(Role.class))).thenReturn(new RoleResponse());

        List<RoleResponse> responses = roleService.getAll();

        assertFalse(responses.isEmpty());
        verify(roleRepository).findAll();
    }

    @Test
    void delete_success() {
        doNothing().when(roleRepository).deleteById(anyString());

        roleService.delete("ADMIN");

        verify(roleRepository).deleteById("ADMIN");
    }
}