package com.kdei.hmsb;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1"})
@ActiveProfiles("test")
class HttpStartupTest extends PostgresTestSupport {
    @Autowired private Environment environment;
    @Autowired private com.kdei.hmsb.repository.UserRepository users;
    @Autowired private com.kdei.hmsb.repository.RoleRepository roles;
    @Autowired private com.kdei.hmsb.util.JwtUtil jwt;

    @Test
    void temporaryPasswordRejectionRetains403ThroughErrorDispatch() throws Exception {
        var user = new com.kdei.hmsb.model.User("Temporary User", java.util.UUID.randomUUID() + "@example.test", "unused-test-hash");
        user.addRole(roles.findByName(com.kdei.hmsb.model.RoleName.ROLE_PATIENT).orElseThrow());
        user.setPasswordChangeRequired(true);
        user = users.save(user);
        String token = jwt.generateToken(new com.kdei.hmsb.security.HospitalUserDetails(user));
        int port = environment.getRequiredProperty("local.server.port", Integer.class);
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/patient/appointments"))
                    .header("Authorization", "Bearer " + token).timeout(Duration.ofSeconds(5)).GET().build();
            assertEquals(403, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());
        }
    }

    @Test
    void embeddedServerStartsAndEnforcesAuthentication() throws Exception {
        int port = environment.getRequiredProperty("local.server.port", Integer.class);
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/patient/appointments"))
                    .timeout(Duration.ofSeconds(5)).GET().build();
            assertEquals(401, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());
        }
    }
}
