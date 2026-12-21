package com.kdei.hmsb;

import com.kdei.hmsb.util.JwtUtil;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {
    private static final String TEST_SECRET = "test-signing-key-only-for-unit-tests-12345678";

    @Test
    void generatedTokenWorksOnlyForItsSubject() {
        JwtUtil jwt = new JwtUtil(TEST_SECRET, 60000);
        var patient = User.withUsername("patient@example.com").password("hash").roles("PATIENT").build();
        String token = jwt.generateToken(patient);
        assertEquals(patient.getUsername(), jwt.extractUsername(token));
        assertTrue(jwt.validateToken(token, patient));
        var other = User.withUsername("other@example.com").password("hash").roles("PATIENT").build();
        assertFalse(jwt.validateToken(token, other));
    }

    @Test
    void signedTokenWithoutExpirationIsRejected() {
        JwtUtil jwt = new JwtUtil(TEST_SECRET, 60000);
        String token = Jwts.builder().setSubject("patient@example.com")
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
        var patient = User.withUsername("patient@example.com").password("hash").roles("PATIENT").build();
        assertFalse(jwt.validateToken(token, patient));
    }

    @Test
    void unsafeConfigurationFailsImmediately() {
        assertThrows(WeakKeyException.class, () -> new JwtUtil("short", 60000));
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil(TEST_SECRET, 0));
    }
}
