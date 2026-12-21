package com.kdei.hmsb;

import com.kdei.hmsb.security.LoginRateLimitFilter;
import com.kdei.hmsb.util.PasswordPolicy;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.time.Clock;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SecurityPolicyTest {
    @Test
    void encodedAuthenticationPathsCannotBypassTheRateLimit() throws Exception {
        LoginRateLimitFilter filter = new LoginRateLimitFilter(Clock.systemUTC(), 1, 60);
        assertTrue(filter.allow("127.0.0.1"));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/%6cogin");
        request.setServletPath("/api/auth/login");
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, response, chain);
        assertEquals(429, response.getStatus());
        verifyNoInteractions(chain);
    }
    @Test
    void passwordsEnforceMinimumLengthAndBcryptByteLimit() {
        assertThrows(IllegalArgumentException.class, () -> PasswordPolicy.validate("short"));
        assertThrows(IllegalArgumentException.class, () -> PasswordPolicy.validate("é".repeat(40)));
        assertThrows(IllegalArgumentException.class, () -> PasswordPolicy.validate(" ".repeat(12)));
        assertDoesNotThrow(() -> PasswordPolicy.validate("a".repeat(12)));
        assertDoesNotThrow(() -> PasswordPolicy.validate("a".repeat(72)));
        assertThrows(IllegalArgumentException.class, () -> PasswordPolicy.validate("a".repeat(73)));
    }

    @Test
    void loginBudgetIsPerClientAndExpires() {
        Clock clock = mock(Clock.class);
        when(clock.millis()).thenReturn(0L, 0L, 0L, 0L, 61000L);
        LoginRateLimitFilter filter = new LoginRateLimitFilter(clock, 2, 60);
        assertTrue(filter.allow("one"));
        assertTrue(filter.allow("one"));
        assertFalse(filter.allow("one"));
        assertTrue(filter.allow("two"));
        assertTrue(filter.allow("one"));
    }

    @Test
    void exhaustedAuthenticationBudgetReturns429WithRetryHeader() throws Exception {
        LoginRateLimitFilter filter = new LoginRateLimitFilter(Clock.systemUTC(), 1, 60);
        assertTrue(filter.allow("127.0.0.1"));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, response, chain);
        assertEquals(429, response.getStatus());
        assertEquals("60", response.getHeader("Retry-After"));
        verifyNoInteractions(chain);
    }
}
