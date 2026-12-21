package com.kdei.hmsb;

import com.kdei.hmsb.security.JwtFilter;
import com.kdei.hmsb.util.JwtUtil;
import io.jsonwebtoken.MalformedJwtException;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtFilterTest {
    @Test
    void unavailableUserDatabaseReturns503WithoutInvokingTheEndpoint() throws Exception {
        JwtUtil jwt = mock(JwtUtil.class);
        UserDetailsService users = mock(UserDetailsService.class);
        when(jwt.extractUsername("token")).thenReturn("patient@example.test");
        when(users.loadUserByUsername("patient@example.test"))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("Unavailable database"));
        JwtFilter filter = new JwtFilter();
        ReflectionTestUtils.setField(filter, "jwtUtil", jwt);
        ReflectionTestUtils.setField(filter, "userDetailsService", users);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, response, chain);
        assertEquals(503, response.getStatus());
        verifyNoInteractions(chain);
    }
    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deletedUserTokenContinuesWithoutAuthentication() throws Exception {
        UserDetailsService users = mock(UserDetailsService.class);
        when(users.loadUserByUsername("deleted@example.com"))
                .thenThrow(new UsernameNotFoundException("Deleted account"));
        checkInvalidToken(users, false);
    }

    @Test
    void tokenThatFailsRevalidationContinuesWithoutAuthentication() throws Exception {
        UserDetailsService users = mock(UserDetailsService.class);
        when(users.loadUserByUsername("deleted@example.com"))
                .thenReturn(User.withUsername("deleted@example.com").password("hash").roles("PATIENT").build());
        checkInvalidToken(users, true);
    }

    private void checkInvalidToken(UserDetailsService users, boolean failValidation) throws Exception {
        JwtUtil jwt = mock(JwtUtil.class);
        when(jwt.extractUsername("token")).thenReturn("deleted@example.com");
        if (failValidation) {
            when(jwt.validateToken(eq("token"), any())).thenThrow(new MalformedJwtException("Invalid token"));
        }
        JwtFilter filter = new JwtFilter();
        ReflectionTestUtils.setField(filter, "jwtUtil", jwt);
        ReflectionTestUtils.setField(filter, "userDetailsService", users);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        assertDoesNotThrow(() -> filter.doFilter(request, response, chain));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }
}
