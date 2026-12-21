package com.kdei.hmsb;

import com.kdei.hmsb.dto.RegistrationRequest;
import com.kdei.hmsb.model.Role;
import com.kdei.hmsb.model.RoleName;
import com.kdei.hmsb.model.User;
import com.kdei.hmsb.repository.RoleRepository;
import com.kdei.hmsb.repository.UserRepository;
import com.kdei.hmsb.service.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserServiceImplTest {
    @Test
    void publicRegistrationAlwaysAssignsPatientRole() {
        UserRepository users = mock(UserRepository.class);
        RoleRepository roles = mock(RoleRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        Role patientRole = new Role(RoleName.ROLE_PATIENT);
        when(users.existsByEmail("new@example.com")).thenReturn(false);
        when(roles.findByName(RoleName.ROLE_PATIENT)).thenReturn(Optional.of(patientRole));
        when(encoder.encode("test-password")).thenReturn("encoded-password");
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserServiceImpl service = new UserServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(service, "userRepository", users);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "roleRepository", roles);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "passwordEncoder", encoder);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "audit", mock(com.kdei.hmsb.service.AuditService.class));

        RegistrationRequest request = new RegistrationRequest();
        request.setName("New User");
        request.setEmail("new@example.com");
        request.setPassword("test-password");
        request.setRole("ROLE_ADMIN");

        User created = service.register(request);

        assertEquals(1, created.getRoles().size());
        assertEquals(RoleName.ROLE_PATIENT, created.getRoles().iterator().next().getName());
        verify(roles).findByName(RoleName.ROLE_PATIENT);
        verify(roles, never()).findByName(RoleName.ROLE_ADMIN);
    }
}
