package com.homevault.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {

    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        // Use a valid base64-encoded 256-bit key
        String secret = "c2VjcmV0LWtleS1mb3ItZGV2ZWxvcG1lbnQtcHVycG9zZXMtb25seS1tdXN0LWJlLWF0LWxlYXN0LTI1Ni1iaXRzLWxvbmc=";
        long expirationMs = 3600000; // 1 hour
        jwtUtil = new JwtUtil(secret, expirationMs);
    }

    @Test
    void generateToken_ShouldCreateValidToken() {
        // When
        String token = jwtUtil.generateToken("testuser");

        // Then
        assertNotNull(token);
        assertFalse(token.isEmpty());
    }

    @Test
    void getUsernameFromToken_ShouldReturnCorrectUsername() {
        // Given
        String username = "testuser";
        String token = jwtUtil.generateToken(username);

        // When
        String extractedUsername = jwtUtil.getUsernameFromToken(token);

        // Then
        assertEquals(username, extractedUsername);
    }

    @Test
    void validateToken_ShouldReturnTrueForValidToken() {
        // Given
        String token = jwtUtil.generateToken("testuser");

        // When
        boolean isValid = jwtUtil.validateToken(token);

        // Then
        assertTrue(isValid);
    }

    @Test
    void validateToken_ShouldReturnFalseForInvalidToken() {
        // Given
        String invalidToken = "invalid.token.value";

        // When
        boolean isValid = jwtUtil.validateToken(invalidToken);

        // Then
        assertFalse(isValid);
    }

    @Test
    void validateToken_ShouldReturnFalseForExpiredToken() {
        // Given - create JWT util with 0 expiration
        JwtUtil expiredJwtUtil = new JwtUtil(
                "c2VjcmV0LWtleS1mb3ItZGV2ZWxvcG1lbnQtcHVycG9zZXMtb25seS1tdXN0LWJlLWF0LWxlYXN0LTI1Ni1iaXRzLWxvbmc=",
                0 // expired immediately
        );

        String token = expiredJwtUtil.generateToken("testuser");

        // Small delay to ensure token is expired
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // When
        boolean isValid = expiredJwtUtil.validateToken(token);

        // Then
        assertFalse(isValid);
    }

    @Test
    void getUsernameFromToken_ShouldFailForInvalidToken() {
        // Given
        String invalidToken = "this-is-not-a-valid-jwt-token";

        // When/Then
        assertThrows(Exception.class, () -> jwtUtil.getUsernameFromToken(invalidToken));
    }

    @Test
    void generateToken_ShouldCreateDifferentTokensForSameUser() {
        // Given
        String username = "testuser";

        // When
        String token1 = jwtUtil.generateToken(username);
        String token2 = jwtUtil.generateToken(username);

        // Then - tokens should be different due to different issuedAt times
        assertNotEquals(token1, token2);
    }
}
