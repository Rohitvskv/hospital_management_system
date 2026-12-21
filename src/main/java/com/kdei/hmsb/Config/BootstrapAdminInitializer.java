package com.kdei.hmsb.Config;

import com.kdei.hmsb.model.RoleName;
import com.kdei.hmsb.model.User;
import com.kdei.hmsb.repository.RoleRepository;
import com.kdei.hmsb.repository.UserRepository;
import com.kdei.hmsb.service.AuditService;
import com.kdei.hmsb.util.PasswordPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Component
public class BootstrapAdminInitializer implements ApplicationRunner {
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final JdbcTemplate jdbc;
    private final String email;
    private final String password;
    public BootstrapAdminInitializer(UserRepository users, RoleRepository roles, PasswordEncoder encoder,
            AuditService audit, JdbcTemplate jdbc, @Value("${app.bootstrap-admin.email:}") String email,
            @Value("${app.bootstrap-admin.password:}") String password) {
        this.users = users;
        this.roles = roles;
        this.encoder = encoder;
        this.audit = audit;
        this.jdbc = jdbc;
        this.email = email.strip().toLowerCase(Locale.ROOT);
        this.password = password;
    }
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank() && password.isBlank()) return;
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") || email.length() > 255) {
            throw new IllegalArgumentException("A valid bootstrap email is required");
        }
        PasswordPolicy.validate(password);
        jdbc.execute("SELECT pg_advisory_xact_lock(hashtext('hms-bootstrap-admin'))");
        if (users.existsByRolesName(RoleName.ROLE_ADMIN)) return;
        if (users.existsByEmail(email)) throw new IllegalStateException("Bootstrap email is already registered");
        User admin = new User("Hospital Administrator", email, encoder.encode(password));
        admin.addRole(roles.findByName(RoleName.ROLE_ADMIN).orElseThrow());
        admin.setPasswordChangeRequired(true);
        User saved = users.save(admin);
        audit.record("ADMIN_BOOTSTRAPPED", "User", saved.getId());
    }
}
