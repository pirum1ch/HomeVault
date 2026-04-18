package com.homevault;

import com.homevault.controller.AuthController;
import com.homevault.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuthControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Test
    void contextLoads() {
        assertNotNull(mockMvc);
        assertNotNull(jwtUtil);
    }

    @Test
    void login_WithValidCredentials_ShouldReturnToken() throws Exception {
        // Given
        String loginRequest = """
                {
                    "username": "admin",
                    "password": "admin"
                }
                """;

        // When
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andReturn();

        // Then
        String responseContent = result.getResponse().getContentAsString();
        assertTrue(responseContent.contains("token"));
        assertTrue(responseContent.length() > 50); // JWT tokens are reasonably long
    }

    @Test
    void login_WithInvalidCredentials_ShouldReturn401() throws Exception {
        // Given
        String loginRequest = """
                {
                    "username": "admin",
                    "password": "wrongpassword"
                }
                """;

        // When/Then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginRequest))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void login_WithEmptyBody_ShouldReturn400() throws Exception {
        // When/Then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_WithMissingFields_ShouldReturn400() throws Exception {
        // Given
        String loginRequest = """
                {
                    "username": "admin"
                }
                """;

        // When/Then - Spring validation should catch missing password
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginRequest))
                .andExpect(status().isBadRequest());
    }

    @Test
    void generatedToken_ShouldBeValid() throws Exception {
        // Given
        String loginRequest = """
                {
                    "username": "admin",
                    "password": "admin"
                }
                """;

        // When
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginRequest))
                .andExpect(status().isOk())
                .andReturn();

        String responseContent = result.getResponse().getContentAsString();
        String token = responseContent.split("\"token\":\"")[1].split("\"")[0];

        // Then - validate the token using JwtUtil
        assertTrue(jwtUtil.validateToken(token));
        assertEquals("admin", jwtUtil.getUsernameFromToken(token));
    }
}
