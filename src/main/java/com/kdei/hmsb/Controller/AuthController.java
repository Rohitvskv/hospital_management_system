package com.kdei.hmsb.Controller;

import com.kdei.hmsb.dto.AuthResponse;
import com.kdei.hmsb.dto.LoginRequest;
import com.kdei.hmsb.dto.RegistrationRequest;
import com.kdei.hmsb.model.User;
import com.kdei.hmsb.service.UserService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.kdei.hmsb.security.HospitalUserDetails;
import com.kdei.hmsb.dto.ChangePasswordRequest;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    @Autowired
    private UserService userService;

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegistrationRequest req) {
        User created = userService.register(req);
        return ResponseEntity.ok(created);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest req) {
        String token = userService.authenticate(req);
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return ResponseEntity.ok(new AuthResponse(token,
                principal instanceof HospitalUserDetails user && user.isPasswordChangeRequired()));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request, Authentication auth) {
        userService.changePassword(auth.getName(), request);
        return ResponseEntity.noContent().build();
    }
}
