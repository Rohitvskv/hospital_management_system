package com.kdei.hmsb;

import com.jayway.jsonpath.JsonPath;
import com.kdei.hmsb.repository.UserRepository;
import com.kdei.hmsb.service.AdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import java.util.Locale;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class CredentialSecurityTest extends PostgresTestSupport {
    @Autowired private WebApplicationContext context;
    @Autowired private AdminService admin;
    @Autowired private UserRepository users;
    private MockMvc mvc;
    private static final String PASSWORD = "initial-test-password";

    @BeforeEach
    void setup() { mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build(); }

    @Test
    void passwordChangeRevokesOldTokensAndCredentials() throws Exception {
        String email = register();
        String token = login(email, PASSWORD, false);
        change(token, PASSWORD, "changed-test-password");
        mvc.perform(get("/api/patient/appointments").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginJson(email, PASSWORD)))
                .andExpect(status().isUnauthorized());
        String replacement = login(email, "changed-test-password", false);
        mvc.perform(get("/api/patient/appointments").header("Authorization", "Bearer " + replacement)).andExpect(status().isOk());
        assertEquals(1, users.findByEmail(email).orElseThrow().getCredentialsVersion());
    }

    @Test
    void adminResetRevokesTokensAndRequiresPasswordChange() throws Exception {
        String email = register();
        String oldToken = login(email, PASSWORD, false);
        Long id = users.findByEmail(email).orElseThrow().getId();
        admin.resetUserPassword(id, "temporary-test-password");
        mvc.perform(get("/api/patient/appointments").header("Authorization", "Bearer " + oldToken)).andExpect(status().isUnauthorized());
        String temporary = login(email, "temporary-test-password", true);
        mvc.perform(get("/api/patient/appointments").header("Authorization", "Bearer " + temporary)).andExpect(status().isForbidden());
        change(temporary, "temporary-test-password", "replacement-test-password");
        String replacement = login(email, "replacement-test-password", false);
        mvc.perform(get("/api/patient/appointments").header("Authorization", "Bearer " + replacement)).andExpect(status().isOk());
        assertEquals(2, users.findByEmail(email).orElseThrow().getCredentialsVersion());
    }

    @Test
    void invalidPasswordChangeLeavesCurrentTokenValid() throws Exception {
        String email = register();
        String token = login(email, PASSWORD, false);
        mvc.perform(post("/api/auth/change-password").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"initial-test-password\",\"newPassword\":\"short\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/patient/appointments").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        assertEquals(0, users.findByEmail(email).orElseThrow().getCredentialsVersion());
    }

    @Test
    void caseInsensitiveLoginAndDuplicateProtectionWork() throws Exception {
        String email = register();
        login(email.toUpperCase(Locale.ROOT), PASSWORD, false);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(email.toUpperCase(Locale.ROOT))))
                .andExpect(status().isConflict());
    }

    @Test
    void healthProbesArePublicAndDoNotExposeDatabaseDetails() throws Exception {
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
    }

    @Test
    void auditTrailRequiresAdministratorAndPaginationIsBounded() throws Exception {
        register();
        mvc.perform(get("/api/admin/audit-events").with(user("patient").roles("PATIENT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/audit-events?size=1").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].action").exists());
        mvc.perform(get("/api/admin/audit-events?size=101").with(user("admin").roles("ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void doctorResponseDoesNotExposeLinkedAccountDetails() throws Exception {
        var department = new com.kdei.hmsb.dto.DepartmentRequest("Department-" + UUID.randomUUID(), "Test");
        Long departmentId = admin.addDepartment(department).getId();
        String email = UUID.randomUUID() + "@example.test";
        String payload = "{\"name\":\"Doctor\",\"email\":\"%s\",\"departmentId\":%d}".formatted(email, departmentId);
        mvc.perform(post("/api/admin/doctors").with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.userId").isNumber())
                .andExpect(jsonPath("$.user").doesNotExist());
    }

    private String register() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(registrationJson(email)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.credentialsVersion").doesNotExist());
        return email;
    }
    private String registrationJson(String email) {
        return "{\"name\":\"Patient\",\"email\":\"%s\",\"password\":\"%s\",\"role\":\"ROLE_PATIENT\"}".formatted(email, PASSWORD);
    }
    private String loginJson(String email, String password) { return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password); }
    private String login(String email, String password, boolean required) throws Exception {
        var result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginJson(email, password)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.passwordChangeRequired").value(required)).andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }
    private void change(String token, String current, String replacement) throws Exception {
        mvc.perform(post("/api/auth/change-password").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, replacement)))
                .andExpect(status().isNoContent());
    }
}
