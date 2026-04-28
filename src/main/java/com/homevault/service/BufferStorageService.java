package com.homevault.service;

import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import com.homevault.exception.InsufficientStorageException;
import com.homevault.repository.FileMetadataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@Service
public class BufferStorageService {

    private static final Logger log = LoggerFactory.getLogger(BufferStorageService.class);
    private static final int BUFFER_SIZE = 8192;
    private static final double SAFETY_MARGIN = 1.1; // 10% safety margin

    private final Path bufferDir;
    private final FileMetadataRepository repository;

    public BufferStorageService(
            @Value("${nas.buffer-dir}") String bufferDirPath,
            FileMetadataRepository repository) {
        this.bufferDir = Paths.get(bufferDirPath);
        this.repository = repository;

        try {
            Files.createDirectories(this.bufferDir);
            log.info("Buffer directory initialized: {}", this.bufferDir.toAbsolutePath());
        } catch (IOException e) {
            throw new RuntimeException("Failed to create buffer directory: " + bufferDirPath, e);
        }
    }

    public FileMetadataEntity storeInBufferProper(MultipartFile file, String mimeType) throws IOException {
        return storeInBufferProper(file, mimeType, null, null);
    }

    public FileMetadataEntity storeInBufferProper(MultipartFile file, String mimeType, String ownerUsername) throws IOException {
        return storeInBufferProper(file, mimeType, ownerUsername, null);
    }

    public FileMetadataEntity storeInBufferProper(MultipartFile file, String mimeType, String ownerUsername, String directory) throws IOException {
        String originalName = file.getOriginalFilename();
        String fileId = java.util.UUID.randomUUID().toString();

        if (originalName == null) {
            originalName = "unknown";
        }

        // Check available disk space
        checkAvailableSpace(file.getSize());

        // Build buffer path: {buffer-dir}/{fileId}_{originalName}
        String safeFileName = sanitizeFileName(originalName);
        Path bufferPath = bufferDir.resolve(fileId + "_" + safeFileName);

        log.info("Storing file in buffer: {} (size: {} bytes)", bufferPath, file.getSize());

        // Save file to disk
        Files.copy(file.getInputStream(), bufferPath, StandardCopyOption.REPLACE_EXISTING);

        // Compute SHA-256
        String checksum = computeSha256(bufferPath);

        // Create metadata entity
        FileMetadataEntity entity = new FileMetadataEntity();
        entity.setId(fileId);
        entity.setOriginalName(originalName);
        entity.setSize(file.getSize());
        entity.setMimeType(mimeType != null ? mimeType : "application/octet-stream");
        entity.setStatus(FileStatus.PENDING);
        entity.setBufferPath(bufferPath.toString());
        entity.setChecksumSha256(checksum);
        entity.setRetryCount(0);
        entity.setOwnerUsername(ownerUsername);
        entity.setDirectory(directory);

        // Save to repository
        entity = repository.save(entity);
        log.info("File metadata saved to DB: {} (owner: {}, dir: {}, status: PENDING, checksum: {})",
                entity.getId(), ownerUsername, directory, checksum);

        return entity;
    }

    private String computeSha256(Path filePath) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[BUFFER_SIZE];

            try (InputStream is = Files.newInputStream(filePath)) {
                int bytesRead;
                while ((bytesRead = is.read(buffer)) != -1) {
                    digest.update(buffer, 0, bytesRead);
                }
            }

            byte[] hashBytes = digest.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    private void checkAvailableSpace(long fileSize) throws IOException {
        Path root = bufferDir.toAbsolutePath().getRoot();
        java.nio.file.FileStore fileStore = Files.getFileStore(root);
        long availableSpace = fileStore.getUnallocatedSpace();
        long requiredSpace = (long) (fileSize * SAFETY_MARGIN);

        if (availableSpace < requiredSpace) {
            String msg = String.format("Insufficient storage on buffer. Required: %d bytes, Available: %d bytes",
                    requiredSpace, availableSpace);
            log.error(msg);
            throw new InsufficientStorageException(msg);
        }

        log.debug("Storage check passed. Required: {} bytes, Available: {} bytes", requiredSpace, availableSpace);
    }

    public void deleteBufferFile(String bufferPath) throws IOException {
        Path path = Paths.get(bufferPath);
        if (Files.exists(path)) {
            Files.delete(path);
            log.info("Buffer file deleted: {}", bufferPath);
        } else {
            log.warn("Buffer file not found, skipping deletion: {}", bufferPath);
        }
    }

    public Path getBufferPath(String fileId) {
        // Find file by ID in buffer directory
        try (var stream = Files.list(bufferDir)) {
            return stream
                    .filter(p -> p.getFileName().toString().startsWith(fileId + "_"))
                    .findFirst()
                    .orElseThrow(() -> new RuntimeException("Buffer file not found for ID: " + fileId));
        } catch (IOException e) {
            throw new RuntimeException("Failed to find buffer file for ID: " + fileId, e);
        }
    }

    private String sanitizeFileName(String fileName) {
        // Remove problematic characters
        return fileName.replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}
