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

    @Test
    void create_success() {
        RoleRequest request = new RoleRequest();
        request.setName("ADMIN");
        request.setDescription("Administrator role");
        request.setPermissions(Set.of("READ_DATA", "WRITE_DATA"));

        Role role = new Role();
        RoleResponse expectedResponse = new RoleResponse();

        when(roleMapper.toRole(request)).thenReturn(role);
        when(permissionRepository.findAllById(request.getPermissions())).thenReturn(List.of(new Permission()));
        when(roleRepository.save(any(Role.class))).thenReturn(role);
        when(roleMapper.toRoleResponse(any(Role.class))).thenReturn(expectedResponse);

        RoleResponse response = roleService.create(request);

        assertNotNull(response);
        verify(permissionRepository).findAllById(request.getPermissions());
        verify(roleRepository).save(any(Role.class));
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