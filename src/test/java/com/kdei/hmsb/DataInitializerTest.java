package com.kdei.hmsb;

import com.kdei.hmsb.Config.DataInitializer;
import com.kdei.hmsb.model.Role;
import com.kdei.hmsb.model.RoleName;
import com.kdei.hmsb.repository.RoleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DataInitializerTest {
    @Test
    void simultaneousRoleCreationDoesNotFailStartupWhenTheRoleExists() {
        RoleRepository repository = existingRoles();
        when(repository.findByName(RoleName.ROLE_ADMIN))
                .thenReturn(Optional.empty(), Optional.of(new Role(RoleName.ROLE_ADMIN)));
        when(repository.save(any())).thenThrow(new DataIntegrityViolationException("Concurrent unique key"));
        assertDoesNotThrow(() -> initializer(repository).run());
        verify(repository).save(any(Role.class));
    }

    @Test
    void unrelatedPersistenceFailureStillFailsStartup() {
        RoleRepository repository = existingRoles();
        when(repository.findByName(RoleName.ROLE_ADMIN)).thenReturn(Optional.empty());
        DataIntegrityViolationException failure = new DataIntegrityViolationException("Persistence failure");
        when(repository.save(any())).thenThrow(failure);
        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> initializer(repository).run()));
    }

    @Test
    void existingRolesAreNotInsertedAgain() {
        RoleRepository repository = existingRoles();
        assertDoesNotThrow(() -> initializer(repository).run());
        verify(repository, never()).save(any());
    }

    private RoleRepository existingRoles() {
        RoleRepository repository = mock(RoleRepository.class);
        when(repository.findByName(any(RoleName.class)))
                .thenAnswer(invocation -> Optional.of(new Role(invocation.getArgument(0))));
        return repository;
    }

    private DataInitializer initializer(RoleRepository repository) {
        DataInitializer initializer = new DataInitializer();
        ReflectionTestUtils.setField(initializer, "roleRepository", repository);
        return initializer;
    }
}
