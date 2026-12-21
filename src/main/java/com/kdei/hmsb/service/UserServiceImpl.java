package com.kdei.hmsb.service;

import com.kdei.hmsb.dto.LoginRequest;
import com.kdei.hmsb.dto.RegistrationRequest;
import com.kdei.hmsb.model.Role;
import com.kdei.hmsb.model.RoleName;
import com.kdei.hmsb.model.User;
import com.kdei.hmsb.repository.RoleRepository;
import com.kdei.hmsb.repository.UserRepository;
import com.kdei.hmsb.util.JwtUtil;
import com.kdei.hmsb.exception.ConflictException;
import com.kdei.hmsb.util.PasswordPolicy;
import com.kdei.hmsb.dto.ChangePasswordRequest;
import org.springframework.security.authentication.BadCredentialsException;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserServiceImpl implements UserService {
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private AuditService audit;


    @Transactional
    public User register(RegistrationRequest req) {
        PasswordPolicy.validate(req.getPassword());
        String email = req.getEmail().strip().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email already registered");
        }
        User user = new User(req.getName(), email, passwordEncoder.encode(req.getPassword()));
        user.setPhone(req.getPhone());
        user.setAddress(req.getAddress());

        // Public self-registration must never grant staff or administrator roles.
        RoleName rn = RoleName.ROLE_PATIENT;
        Role role = roleRepository.findByName(rn).orElse(null);
        if (role == null) {
            role = roleRepository.save(new Role(rn));
        }
        user.addRole(role);
        User saved = userRepository.save(user);
        audit.record("USER_REGISTERED", "User", saved.getId());
        return saved;
    }


    public String authenticate(LoginRequest req) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.getEmail(), req.getPassword())
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);
        UserDetails ud = (UserDetails) authentication.getPrincipal();
        return jwtUtil.generateToken(ud);
    }

    @Override
    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        PasswordPolicy.validate(request.newPassword());
        User user = userRepository.findByEmailForUpdate(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new BadCredentialsException("Invalid credentials");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new IllegalArgumentException("The new password must differ from the current password");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangeRequired(false);
        user.invalidateTokens();
        userRepository.save(user);
        audit.record("PASSWORD_CHANGED", "User", user.getId());
    }
}
