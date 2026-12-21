package com.kdei.hmsb;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class ApiSecurityTest extends PostgresTestSupport {
    @Autowired
    private WebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void invalidRegistrationIsRejectedByBeanValidation() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"", "email":"not-an-email", "password":"x", "role":"ROLE_PATIENT"}
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anonymousPatientRequestIsUnauthorized() throws Exception {
        mvc.perform(get("/api/patient/appointments")).andExpect(status().isUnauthorized());
    }

    @Test
    void malformedBearerTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/patient/appointments").header("Authorization", "Bearer malformed"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void apiDocumentationIsAvailable() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.paths['/api/patient/appointments']").exists());
    }

    @Test
    void registrationLoginAndRoleEnforcementWorkTogetherWithoutASession() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Test Patient", "email":"%s", "password":"test-password", "role":"ROLE_ADMIN"}
                        """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0].name").value("ROLE_PATIENT"))
                .andExpect(jsonPath("$.password").doesNotExist());
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s", "password":"test-password"}
                        """.formatted(email)))
                .andExpect(status().isOk()).andReturn();
        assertNull(login.getRequest().getSession(false));
        String token = JsonPath.read(login.getResponse().getContentAsString(), "$.token");
        mvc.perform(get("/api/patient/appointments").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/departments").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void badCredentialsReturnUnauthorized() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"missing@example.com\",\"password\":\"incorrect\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void negativeStockReturnsBadRequest() throws Exception {
        mvc.perform(put("/api/pharmacy/stock").with(user("pharmacist").roles("PHARMACIST"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"medicineName\":\"Medicine\",\"quantity\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid request values"));
    }

    @Test
    void missingLabResultReturnsBadRequest() throws Exception {
        mvc.perform(post("/api/lab/results").with(user("technician").roles("LABTECHNICIAN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"testRequestId\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void blankCheckinStatusReturnsBadRequest() throws Exception {
        mvc.perform(put("/api/receptionist/appointments/1/checkin")
                .with(user("receptionist").roles("RECEPTIONIST"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingDoctorReturnsNotFound() throws Exception {
        mvc.perform(put("/api/admin/doctors/999999999").with(user("administrator").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Missing Doctor", "email":"missing-doctor@example.com", "departmentId":1}
                        """))
                .andExpect(status().isNotFound());
    }

    @Test
    void duplicateRegistrationReturnsConflict() throws Exception {
        String payload = """
                {"name":"Patient", "email":"%s@example.com", "password":"test-password", "role":"ROLE_PATIENT"}
                """.formatted(UUID.randomUUID());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isConflict());
    }
}
