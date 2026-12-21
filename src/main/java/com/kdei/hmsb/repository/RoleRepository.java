package com.kdei.hmsb.repository;

import com.kdei.hmsb.model.Role;
import com.kdei.hmsb.model.RoleName;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByName(RoleName name);
}
