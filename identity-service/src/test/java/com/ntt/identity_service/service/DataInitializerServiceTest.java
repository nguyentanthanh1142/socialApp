package com.ntt.identity_service.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.Set;

import com.ntt.identity_service.constant.PredefindRole;
import com.ntt.identity_service.entity.Role;
import com.ntt.identity_service.entity.User;
import com.ntt.identity_service.enums.UserStatus;
import com.ntt.identity_service.repository.RoleRepository;
import com.ntt.identity_service.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.crypto.password.PasswordEncoder;

class DataInitializerServiceTest {

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private DataInitializerService dataInitializerService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void initAdminUser_createsAdminRoleAndUser_success() {
        Role adminRole = Role.builder()
                .name(PredefindRole.ADMIN)
                .description("Administrator")
                .build();
        when(roleRepository.findById(PredefindRole.ADMIN)).thenReturn(Optional.empty());
        when(roleRepository.save(any())).thenReturn(adminRole);

        User adminUser = User.builder()
                .username("admin")
                .email("admin@ntt.com")
                .emailVerified(true)
                .status(UserStatus.ACTIVE)
                .roles(Set.of(adminRole))
                .build();
        when(userRepository.findByUsername("admin")).thenReturn(Optional.empty());
        when(userRepository.save(any())).thenReturn(adminUser);

        dataInitializerService.initAdminUser();

        verify(roleRepository, times(2)).save(any());
        verify(userRepository, times(1)).save(any());
    }
}
