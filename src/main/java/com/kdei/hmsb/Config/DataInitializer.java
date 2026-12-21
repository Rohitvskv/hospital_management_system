package com.kdei.hmsb.Config;

import com.kdei.hmsb.model.Role;
import com.kdei.hmsb.model.RoleName;
import com.kdei.hmsb.repository.RoleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.dao.DataIntegrityViolationException;

@Component
public class DataInitializer implements CommandLineRunner {
    @Autowired
    private RoleRepository roleRepository;
    @Override
    public void run(String... args) throws Exception {
        for (RoleName name : RoleName.values()) {
            if (roleRepository.findByName(name).isEmpty()) {
                try {
                    roleRepository.save(new Role(name));
                } catch (DataIntegrityViolationException exception) {
                    // Another instance may have committed the same role first.
                    // Repository save has its own transaction, so it has rolled back here.
                    if (roleRepository.findByName(name).isEmpty()) {
                        throw exception;
                    }
                }
            }
        }
    }
}
