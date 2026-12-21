package com.kdei.hmsb.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

@Component
public class LoginRateLimitFilter extends OncePerRequestFilter {
    private static final int MAX_CLIENTS = 10000;
    private final Clock clock;
    private final int maximum;
    private final long windowMillis;
    private final Map<String, Window> clients = new HashMap<>();
    private record Window(long startedAt, int attempts) {}

    public LoginRateLimitFilter(Clock clock,
            @Value("${app.security.login-rate-limit.max-attempts:10}") int maximum,
            @Value("${app.security.login-rate-limit.window-seconds:60}") long seconds) {
        if (maximum < 1 || seconds < 1 || seconds > 3600) throw new IllegalArgumentException("Invalid rate-limit settings");
        this.clock = clock;
        this.maximum = maximum;
        this.windowMillis = seconds * 1000;
    }

    public synchronized boolean allow(String client) {
        long now = clock.millis();
        Window current = clients.get(client);
        if (current == null || now - current.startedAt() >= windowMillis) {
            if (clients.size() >= MAX_CLIENTS) {
                clients.entrySet().removeIf(entry -> now - entry.getValue().startedAt() >= windowMillis);
                if (!clients.containsKey(client) && clients.size() >= MAX_CLIENTS) return false;
            }
            clients.put(client, new Window(now, 1));
            return true;
        }
        if (current.attempts() >= maximum) return false;
        clients.put(client, new Window(current.startedAt(), current.attempts() + 1));
        return true;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Servlet paths are decoded; raw URI matching would miss encoded login URLs.
        String path = request.getServletPath();
        if (path.isEmpty()) path = request.getRequestURI().substring(request.getContextPath().length());
        if ("POST".equals(request.getMethod()) && ("/api/auth/login".equals(path) || "/api/auth/register".equals(path)
                || "/api/auth/change-password".equals(path))
                && !allow(request.getRemoteAddr())) {
            response.setStatus(429);
            response.setHeader("Retry-After", Long.toString(windowMillis / 1000));
            response.setContentType("application/problem+json");
            response.getWriter().write("{\"status\":429,\"title\":\"Too Many Requests\",\"detail\":\"Authentication request limit reached\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
