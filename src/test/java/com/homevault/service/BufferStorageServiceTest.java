package com.homevault.service;

import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import com.homevault.exception.InsufficientStorageException;
import com.homevault.repository.FileMetadataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BufferStorageServiceTest {

    private BufferStorageService bufferStorageService;
    private FileMetadataRepository repository;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        repository = mock(FileMetadataRepository.class);

        when(repository.save(any(FileMetadataEntity.class))).thenAnswer(invocation -> {
            FileMetadataEntity entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(UUID.randomUUID().toString());
            }
            return entity;
        });

        bufferStorageService = new BufferStorageService(
                tempDir.toString(),
                repository
        );
    }

    @Test
    void storeInBufferProper_ShouldSaveFileAndComputeChecksum() throws IOException {
        // Given
        byte[] content = "Hello, World!".getBytes();
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "test.txt",
                "text/plain",
                content
        );

        // When
        FileMetadataEntity entity = bufferStorageService.storeInBufferProper(file, "text/plain");

        // Then
        assertNotNull(entity);
        assertNotNull(entity.getId());
        assertEquals("test.txt", entity.getOriginalName());
        assertEquals(content.length, entity.getSize());
        assertEquals("text/plain", entity.getMimeType());
        assertEquals(FileStatus.PENDING, entity.getStatus());
        assertNotNull(entity.getChecksumSha256());
        assertEquals(64, entity.getChecksumSha256().length()); // SHA-256 hex length

        // Verify file was saved
        Path bufferPath = Path.of(entity.getBufferPath());
        assertTrue(Files.exists(bufferPath));
        assertArrayEquals(content, Files.readAllBytes(bufferPath));

        // Verify repository save was called
        verify(repository).save(any(FileMetadataEntity.class));
    }

    @Test
    void storeInBufferProper_ShouldGenerateUniqueFileIds() throws IOException {
        // Given
        MockMultipartFile file1 = new MockMultipartFile("file", "file1.txt", "text/plain", "content1".getBytes());
        MockMultipartFile file2 = new MockMultipartFile("file", "file1.txt", "text/plain", "content2".getBytes());

        // When
        FileMetadataEntity entity1 = bufferStorageService.storeInBufferProper(file1, "text/plain");
        FileMetadataEntity entity2 = bufferStorageService.storeInBufferProper(file2, "text/plain");

        // Then
        assertNotEquals(entity1.getId(), entity2.getId());
        assertNotEquals(entity1.getBufferPath(), entity2.getBufferPath());
    }

    @Test
    void storeInBufferProper_ShouldSanitizeFileName() throws IOException {
        // Given
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "file/with:bad*chars.txt",
                "text/plain",
                "content".getBytes()
        );

        // When
        FileMetadataEntity entity = bufferStorageService.storeInBufferProper(file, "text/plain");

        // Then
        Path bufferPath = Path.of(entity.getBufferPath());
        String fileName = bufferPath.getFileName().toString();
        assertFalse(fileName.contains("/"));
        assertFalse(fileName.contains(":"));
        assertFalse(fileName.contains("*"));
    }

    @Test
    void storeInBufferProper_ShouldHandleNullMimeType() throws IOException {
        // Given
        MockMultipartFile file = new MockMultipartFile("file", "test.bin", null, "content".getBytes());

        // When
        FileMetadataEntity entity = bufferStorageService.storeInBufferProper(file, null);

        // Then
        assertEquals("application/octet-stream", entity.getMimeType());
    }

    @Test
    void deleteBufferFile_ShouldDeleteFile() throws IOException {
        // Given
        MockMultipartFile file = new MockMultipartFile("file", "test.txt", "text/plain", "content".getBytes());
        FileMetadataEntity entity = bufferStorageService.storeInBufferProper(file, "text/plain");
        String bufferPath = entity.getBufferPath();

        // When
        bufferStorageService.deleteBufferFile(bufferPath);

        // Then
        assertFalse(Files.exists(Path.of(bufferPath)));
    }

    @Test
    void deleteBufferFile_ShouldHandleNonExistentFile() throws IOException {
        // When/Then - should not throw exception
        assertDoesNotThrow(() -> bufferStorageService.deleteBufferFile("/non/existent/path"));
    }

    @Test
    void computeSha256_ShouldBeConsistent() throws IOException {
        // Given
        byte[] content = "Test content".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "test.txt", "text/plain", content);

        // When
        FileMetadataEntity entity1 = bufferStorageService.storeInBufferProper(file, "text/plain");

        byte[] content2 = "Test content".getBytes();
        MockMultipartFile file2 = new MockMultipartFile("file", "test2.txt", "text/plain", content2);
        FileMetadataEntity entity2 = bufferStorageService.storeInBufferProper(file2, "text/plain");

        // Then - same content should have same checksum
        assertEquals(entity1.getChecksumSha256(), entity2.getChecksumSha256());
    }

    @Test
    void computeSha256_ShouldDifferForDifferentContent() throws IOException {
        // Given
        MockMultipartFile file1 = new MockMultipartFile("file", "test1.txt", "text/plain", "content1".getBytes());
        MockMultipartFile file2 = new MockMultipartFile("file", "test2.txt", "text/plain", "content2".getBytes());

        // When
        FileMetadataEntity entity1 = bufferStorageService.storeInBufferProper(file1, "text/plain");
        FileMetadataEntity entity2 = bufferStorageService.storeInBufferProper(file2, "text/plain");

        // Then
        assertNotEquals(entity1.getChecksumSha256(), entity2.getChecksumSha256());
    }
}
