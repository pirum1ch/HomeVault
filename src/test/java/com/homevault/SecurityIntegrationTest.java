package com.homevault;

import com.homevault.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests for security configuration - verifies that endpoints are properly protected.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Test
    void healthEndpoint_ShouldBePublic() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk());
    }

    @Test
    void nasHealthEndpoint_ShouldBePublic() throws Exception {
        mockMvc.perform(get("/health/nas"))
                .andExpect(status().isOk());
    }

    @Test
    void loginEndpoint_ShouldBePublic() throws Exception {
        String loginRequest = """
                {
                    "username": "admin",
                    "password": "admin"
                }
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginRequest))
                .andExpect(status().isOk());
    }

    @Test
    void uploadEndpoint_ShouldRequireAuth() throws Exception {
        mockMvc.perform(multipart("/api/upload")
                        .file("file", "test content".getBytes()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void filesEndpoint_ShouldRequireAuth() throws Exception {
        mockMvc.perform(get("/api/files"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void filesEndpoint_WithValidAuth_ShouldSucceed() throws Exception {
        String token = jwtUtil.generateToken("admin");

        mockMvc.perform(get("/api/files")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void filesEndpoint_WithInvalidToken_ShouldReturn401() throws Exception {
        mockMvc.perform(get("/api/files")
                        .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nasConnectionsEndpoint_ShouldRequireAuth() throws Exception {
        mockMvc.perform(get("/api/nas/connections"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nasConnectionsEndpoint_WithAdminToken_ShouldSucceed() throws Exception {
        String token = jwtUtil.generateToken("admin");
        mockMvc.perform(get("/api/nas/connections")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void nasBrowseEndpoint_ShouldRequireAuth() throws Exception {
        mockMvc.perform(get("/api/nas/browse"))
                .andExpect(status().isUnauthorized());
    }
}
