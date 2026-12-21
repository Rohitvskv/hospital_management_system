package com.kdei.hmsb.util;

import java.nio.charset.StandardCharsets;

public final class PasswordPolicy {
    private PasswordPolicy() {}
    public static void validate(String password) {
        if (password == null || password.codePointCount(0, password.length()) < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72 || password.isBlank()) {
            throw new IllegalArgumentException("Passwords require at least 12 characters and at most 72 UTF-8 bytes");
        }
    }
}
