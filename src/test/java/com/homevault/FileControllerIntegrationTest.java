package com.homevault;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import com.homevault.repository.FileMetadataRepository;
import com.homevault.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class FileControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private FileMetadataRepository repository;

    @Autowired
    private ObjectMapper objectMapper;

    @TempDir
    Path tempDir;

    private String authToken;

    @BeforeEach
    void setUp() {
        authToken = jwtUtil.generateToken("admin");
        repository.deleteAll();
    }

    @Test
    void uploadFile_WithValidFile_ShouldReturn202() throws Exception {
        // Given
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "test.txt",
                "text/plain",
                "Hello, World!".getBytes()
        );

        // When
        MvcResult result = mockMvc.perform(multipart("/api/upload")
                        .file(file)
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isAccepted())
                .andExpect(header().exists("Location"))
                .andReturn();

        // Then
        String responseContent = result.getResponse().getContentAsString();
        assertTrue(responseContent.contains("id"));
        assertTrue(responseContent.contains("test.txt"));
    }

    @Test
    void uploadFile_WithoutAuth_ShouldReturn401() throws Exception {
        // Given
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "test.txt",
                "text/plain",
                "content".getBytes()
        );

        // When/Then
        mockMvc.perform(multipart("/api/upload")
                        .file(file))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getAllFiles_ShouldReturnEmptyList() throws Exception {
        // When/Then
        mockMvc.perform(get("/api/files")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(25));
    }

    @Test
    void getAllFiles_AfterUpload_ShouldReturnFiles() throws Exception {
        // Given - upload a file first
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "test.txt",
                "text/plain",
                "Test content".getBytes()
        );

        mockMvc.perform(multipart("/api/upload")
                        .file(file)
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isAccepted());

        // When
        mockMvc.perform(get("/api/files")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].originalName").value("test.txt"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void getFileById_WithValidId_ShouldReturnFile() throws Exception {
        // Given - create and save entity
        FileMetadataEntity entity = createTestEntity("test.txt", "text/plain");
        repository.save(entity);

        // When/Then
        mockMvc.perform(get("/api/files/" + entity.getId())
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(entity.getId()))
                .andExpect(jsonPath("$.originalName").value("test.txt"));
    }

    @Test
    void getFileById_WithInvalidId_ShouldReturn404() throws Exception {
        // When/Then
        mockMvc.perform(get("/api/files/nonexistent-id")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteFile_WithValidId_ShouldReturn204() throws Exception {
        // Given
        FileMetadataEntity entity = createTestEntity("test.txt", "text/plain");
        repository.save(entity);

        // When/Then
        mockMvc.perform(delete("/api/files/" + entity.getId())
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isNoContent());

        // Verify deleted from DB
        assertFalse(repository.existsById(entity.getId()));
    }

    @Test
    void deleteFile_WithInvalidId_ShouldReturn404() throws Exception {
        // When/Then
        mockMvc.perform(delete("/api/files/nonexistent-id")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void previewFile_TextFile_ShouldReturnTextContent() throws Exception {
        // Given
        Path testFile = tempDir.resolve("test.txt");
        Files.writeString(testFile, "This is test content for preview");

        FileMetadataEntity entity = createTestEntity("test.txt", "text/plain");
        entity.setBufferPath(testFile.toString());
        repository.save(entity);

        // When/Then
        mockMvc.perform(get("/api/files/" + entity.getId() + "/preview")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(content().string("This is test content for preview"));
    }

    @Test
    void previewFile_WithNonExistentId_ShouldReturn404() throws Exception {
        // When/Then
        mockMvc.perform(get("/api/files/nonexistent/preview")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isNotFound());
    }

    private FileMetadataEntity createTestEntity(String name, String mimeType) {
        FileMetadataEntity entity = new FileMetadataEntity();
        entity.setId(java.util.UUID.randomUUID().toString());
        entity.setOriginalName(name);
        entity.setMimeType(mimeType);
        entity.setSize(100);
        entity.setStatus(FileStatus.PENDING);
        entity.setBufferPath(tempDir.resolve(name).toString());
        entity.setChecksumSha256("abc123");
        entity.setCreatedAt(LocalDateTime.now());
        entity.setRetryCount(0);
        return entity;
    }
}
