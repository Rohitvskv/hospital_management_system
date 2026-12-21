package com.kdei.hmsb;

import com.kdei.hmsb.Config.BootstrapAdminInitializer;
import com.kdei.hmsb.model.*;
import com.kdei.hmsb.repository.*;
import com.kdei.hmsb.service.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BootstrapAdminTest {
    @Test
    void disabledBootstrapDoesNotTouchTheDatabase() {
        UserRepository users = mock(UserRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        initializer(users, mock(RoleRepository.class), mock(PasswordEncoder.class), jdbc, "", "").run(null);
        verifyNoInteractions(users, jdbc);
    }

    @Test
    void existingAdministratorIsNeverResetByBootstrap() {
        UserRepository users = mock(UserRepository.class);
        when(users.existsByRolesName(RoleName.ROLE_ADMIN)).thenReturn(true);
        initializer(users, mock(RoleRepository.class), mock(PasswordEncoder.class), mock(JdbcTemplate.class),
                "admin@example.test", "bootstrap-test-password").run(null);
        verify(users, never()).save(any());
    }

    @Test
    void bootstrapCreatesAnAdministratorWithMandatoryPasswordChange() {
        UserRepository users = mock(UserRepository.class);
        RoleRepository roles = mock(RoleRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(roles.findByName(RoleName.ROLE_ADMIN)).thenReturn(Optional.of(new Role(RoleName.ROLE_ADMIN)));
        when(encoder.encode("bootstrap-test-password")).thenReturn("encoded-hash");
        when(users.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            assertEquals("encoded-hash", user.getPassword());
            assertTrue(user.isPasswordChangeRequired());
            assertEquals(RoleName.ROLE_ADMIN, user.getRoles().iterator().next().getName());
            return user;
        });
        initializer(users, roles, encoder, mock(JdbcTemplate.class), "admin@example.test", "bootstrap-test-password").run(null);
        verify(users).save(any(User.class));
    }

    @Test
    void bootstrapCannotElevateAnExistingPatient() {
        UserRepository users = mock(UserRepository.class);
        when(users.existsByEmail("patient@example.test")).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> initializer(users, mock(RoleRepository.class), mock(PasswordEncoder.class),
                mock(JdbcTemplate.class), "patient@example.test", "bootstrap-test-password").run(null));
        verify(users, never()).save(any());
    }

    private BootstrapAdminInitializer initializer(UserRepository users, RoleRepository roles,
            PasswordEncoder encoder, JdbcTemplate jdbc, String email, String password) {
        return new BootstrapAdminInitializer(users, roles, encoder, mock(AuditService.class), jdbc, email, password);
    }
}
