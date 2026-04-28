package com.homevault;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homevault.dto.CreateUserRequest;
import com.homevault.dto.NasConnectionCreateRequest;
import com.homevault.dto.NasConnectionUpdateRequest;
import com.homevault.entity.UserRole;
import com.homevault.repository.NasConnectionRepository;
import com.homevault.repository.UserRepository;
import com.homevault.security.JwtUtil;
import com.homevault.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class NasConnectionControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private NasConnectionRepository nasConnectionRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;
    private String userToken;

    @BeforeEach
    void setUp() {
        nasConnectionRepository.deleteAll();
        adminToken = jwtUtil.generateToken("admin");

        if (!userRepository.existsByUsername("testuser")) {
            userService.createUser(new CreateUserRequest("Test User", "testuser", "password123", UserRole.USER));
        }
        userToken = jwtUtil.generateToken("testuser");
    }

    @Test
    void listConnections_AsAdmin_Returns200() throws Exception {
        mockMvc.perform(get("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    void listConnections_Anonymous_Returns401() throws Exception {
        mockMvc.perform(get("/api/nas/connections"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listConnections_AsUser_Returns403() throws Exception {
        mockMvc.perform(get("/api/nas/connections")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void createConnection_ValidPayload_Returns201() throws Exception {
        NasConnectionCreateRequest request = new NasConnectionCreateRequest(
                "Test NAS", "192.168.1.1", "files", "user", "pass", "/data", null, null);

        mockMvc.perform(post("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Test NAS"))
                .andExpect(jsonPath("$.host").value("192.168.1.1"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void createConnection_DuplicateName_Returns400() throws Exception {
        NasConnectionCreateRequest request = new NasConnectionCreateRequest(
                "Duplicate", "192.168.1.1", "files", "user", "pass", "/", null, null);

        mockMvc.perform(post("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createConnection_MissingHost_Returns400() throws Exception {
        String json = """
                {"name": "Bad", "share": "files"}
                """;

        mockMvc.perform(post("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateConnection_ChangeName_Returns200() throws Exception {
        NasConnectionCreateRequest create = new NasConnectionCreateRequest(
                "Original", "192.168.1.1", "files", null, null, "/", null, null);

        String createResult = mockMvc.perform(post("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(create)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String id = objectMapper.readTree(createResult).get("id").asText();

        NasConnectionUpdateRequest update = new NasConnectionUpdateRequest(
                "Renamed", null, null, null, null, null, null, null);

        mockMvc.perform(put("/api/nas/connections/" + id)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed"));
    }

    @Test
    void deleteConnection_Returns204() throws Exception {
        NasConnectionCreateRequest create = new NasConnectionCreateRequest(
                "ToDelete", "192.168.1.1", "files", null, null, "/", null, null);

        String createResult = mockMvc.perform(post("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(create)))
                .andReturn().getResponse().getContentAsString();

        String id = objectMapper.readTree(createResult).get("id").asText();

        mockMvc.perform(delete("/api/nas/connections/" + id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/nas/connections/" + id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void activateConnection_SetsActiveTrue() throws Exception {
        NasConnectionCreateRequest first = new NasConnectionCreateRequest(
                "First", "192.168.1.1", "share1", null, null, "/", null, null);
        NasConnectionCreateRequest second = new NasConnectionCreateRequest(
                "Second", "192.168.1.2", "share2", null, null, "/", null, null);

        String r1 = mockMvc.perform(post("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(first)))
                .andReturn().getResponse().getContentAsString();
        String id1 = objectMapper.readTree(r1).get("id").asText();

        String r2 = mockMvc.perform(post("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(second)))
                .andReturn().getResponse().getContentAsString();
        String id2 = objectMapper.readTree(r2).get("id").asText();

        mockMvc.perform(post("/api/nas/connections/" + id1 + "/activate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        // Activating second should deactivate first
        mockMvc.perform(post("/api/nas/connections/" + id2 + "/activate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/nas/connections/" + id1)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void testConnection_UsesPOST() throws Exception {
        NasConnectionCreateRequest create = new NasConnectionCreateRequest(
                "Test", "192.168.1.1", "files", "user", "pass", "/", null, null);

        String result = mockMvc.perform(post("/api/nas/connections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(create)))
                .andReturn().getResponse().getContentAsString();

        String id = objectMapper.readTree(result).get("id").asText();

        // Verify POST is used (GET should return 405)
        mockMvc.perform(get("/api/nas/connections/" + id + "/test")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(post("/api/nas/connections/" + id + "/test")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reachable").isBoolean())
                .andExpect(jsonPath("$.connectionId").value(id));
    }
}
