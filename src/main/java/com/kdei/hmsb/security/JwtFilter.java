package com.kdei.hmsb.security;

import com.kdei.hmsb.util.JwtUtil;
import io.jsonwebtoken.JwtException;
import org.springframework.dao.DataAccessResourceFailureException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtFilter extends OncePerRequestFilter {
    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private UserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        final String header = request.getHeader("Authorization");
        String token = null;
        String username = null;
        if (header != null && header.startsWith("Bearer ")) {
            token = header.substring(7);
            try {
                username = jwtUtil.extractUsername(token);
            } catch (JwtException | IllegalArgumentException e) {
                // Invalid bearer tokens remain unauthenticated.
            }
        }

        if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                UserDetails userDetails = userDetailsService.loadUserByUsername(username);
                if (jwtUtil.validateToken(token, userDetails)) {
                    if (userDetails instanceof HospitalUserDetails hospitalUser && hospitalUser.isPasswordChangeRequired()
                            && !request.getRequestURI().equals(request.getContextPath() + "/api/auth/change-password")
                            && !request.getRequestURI().equals(request.getContextPath() + "/api/auth/login")) {
                        response.sendError(HttpServletResponse.SC_FORBIDDEN, "Password change required");
                        return;
                    }
                    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (UsernameNotFoundException | JwtException | IllegalArgumentException ex) {
                // Also handle tokens that expire between parsing and revalidation.
                SecurityContextHolder.clearContext();
            } catch (DataAccessResourceFailureException ex) {
                response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Authentication service temporarily unavailable");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
