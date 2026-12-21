package com.kdei.hmsb.dto;

public class AuthResponse {
    private String token;
    private boolean passwordChangeRequired;

    public AuthResponse() {
    }

    public AuthResponse(String token) {
        this.token = token;
    }
    public AuthResponse(String token, boolean passwordChangeRequired) {
        this.token = token;
        this.passwordChangeRequired = passwordChangeRequired;
    }
    public boolean isPasswordChangeRequired() { return passwordChangeRequired; }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }
}
