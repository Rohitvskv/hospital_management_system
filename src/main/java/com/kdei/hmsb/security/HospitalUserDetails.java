package com.kdei.hmsb.security;

import com.kdei.hmsb.model.User;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

public class HospitalUserDetails extends org.springframework.security.core.userdetails.User {
    private final long credentialsVersion;
    private final boolean passwordChangeRequired;
    public HospitalUserDetails(User user) {
        super(user.getEmail(), user.getPassword(), user.getRoles().stream()
                .map(role -> new SimpleGrantedAuthority(role.getName().name())).toList());
        credentialsVersion = user.getCredentialsVersion();
        passwordChangeRequired = user.isPasswordChangeRequired();
    }
    public long getCredentialsVersion() { return credentialsVersion; }
    public boolean isPasswordChangeRequired() { return passwordChangeRequired; }
}
