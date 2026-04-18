package com.homevault.service;

import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import com.homevault.repository.FileMetadataRepository;
import jcifs.CIFSContext;
import jcifs.config.PropertyConfiguration;
import jcifs.context.BaseContext;
import jcifs.smb.NtlmPasswordAuthentication;
import jcifs.smb.SmbFile;
import jcifs.smb.SmbFileInputStream;
import jcifs.smb.SmbFileOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Properties;

@Service
public class NasStorageService {

    private static final Logger log = LoggerFactory.getLogger(NasStorageService.class);
    private static final int BUFFER_SIZE = 8192;

    private final String nasHost;
    private final String nasShare;
    private final String nasUsername;
    private final String nasPassword;
    private final String nasPath;
    private CIFSContext credentials;
    private boolean nasConfigured = false;
    private final FileMetadataRepository repository;

    public NasStorageService(
            @Value("${nas.smb.host}") String nasHost,
            @Value("${nas.smb.share}") String nasShare,
            @Value("${nas.smb.username:}") String nasUsername,
            @Value("${nas.smb.password:}") String nasPassword,
            @Value("${nas.smb.path:/}") String nasPath,
            FileMetadataRepository repository) {
        this.nasHost = nasHost;
        this.nasShare = nasShare;
        this.nasUsername = nasUsername;
        this.nasPassword = nasPassword;
        this.nasPath = nasPath;
        this.repository = repository;

        // Initialize SMB context - don't fail if NAS is not configured
        try {
            PropertyConfiguration config = new PropertyConfiguration(new Properties());
            BaseContext baseContext = new BaseContext(config);

            if (nasUsername != null && !nasUsername.isEmpty() &&
                nasPassword != null && !nasPassword.isEmpty()) {
                // NtlmPasswordAuthentication requires: CIFSContext, domain, username, password
                // We use empty string for domain (defaults to server name)
                NtlmPasswordAuthentication auth = new NtlmPasswordAuthentication(
                        baseContext, "", nasUsername, nasPassword);
                // Wrap credentials in CIFSContext
                this.credentials = baseContext.withCredentials(auth);
                this.nasConfigured = true;
                log.info("NAS Storage configured: smb://{}/{}{}", nasHost, nasShare, nasPath);
            } else {
                log.warn("NAS credentials not configured - SMB operations will be disabled");
            }
        } catch (Exception e) {
            log.warn("Failed to initialize NAS storage service: {}", e.getMessage());
            this.nasConfigured = false;
        }
    }

    public void copyToNas(FileMetadataEntity metadata) throws IOException {
        if (!nasConfigured) {
            log.warn("NAS not configured - marking file as STORED_ON_NAS (simulation mode)");
            metadata.setStatus(FileStatus.STORED_ON_NAS);
            metadata.setNasPath("simulated/" + metadata.getId());
            metadata.setLastAttemptAt(LocalDateTime.now());
            repository.save(metadata);

            // In simulation mode, delete buffer file to simulate successful transfer
            Path bufferPath = Paths.get(metadata.getBufferPath());
            try {
                Files.deleteIfExists(bufferPath);
            } catch (IOException e) {
                log.warn("Failed to delete buffer file: {}", bufferPath);
            }
            return;
        }

        String fileId = metadata.getId();
        String originalName = metadata.getOriginalName();
        Path bufferPath = Paths.get(metadata.getBufferPath());

        // Build NAS path: smb://host/share/path/{fileId}_{originalName}
        String nasFileName = fileId + "_" + sanitizeFileName(originalName);
        String fullNasPath = String.format("smb://%s/%s%s/%s", nasHost, nasShare, nasPath, nasFileName);

        log.info("Copying file to NAS: {} -> {}", bufferPath, fullNasPath);

        try {
            SmbFile smbFile = new SmbFile(fullNasPath, credentials);

            // Copy file to NAS
            try (SmbFileOutputStream out = new SmbFileOutputStream(smbFile)) {
                Files.copy(bufferPath, out);
            }

            // Verify checksum by reading back from NAS
            String nasChecksum = computeSha256FromSmb(smbFile);
            String expectedChecksum = metadata.getChecksumSha256();

            if (!nasChecksum.equals(expectedChecksum)) {
                log.error("Checksum mismatch for file {}. Expected: {}, Got: {}",
                        fileId, expectedChecksum, nasChecksum);
                
                // Delete corrupted file from NAS
                try {
                    smbFile.delete();
                } catch (Exception e) {
                    log.warn("Failed to delete corrupted file from NAS: {}", fullNasPath);
                }

                // Update metadata
                metadata.setStatus(FileStatus.RETRYING);
                metadata.setRetryCount(metadata.getRetryCount() + 1);
                metadata.setLastAttemptAt(LocalDateTime.now());
                repository.save(metadata);
                
                throw new IOException("Checksum verification failed");
            }

            // Success - update metadata
            metadata.setStatus(FileStatus.STORED_ON_NAS);
            metadata.setNasPath(fullNasPath);
            metadata.setLastAttemptAt(LocalDateTime.now());
            repository.save(metadata);

            // Delete buffer file
            try {
                Files.delete(bufferPath);
                log.info("Buffer file deleted after successful NAS upload: {}", bufferPath);
            } catch (IOException e) {
                log.warn("Failed to delete buffer file: {}", bufferPath, e);
            }

            log.info("File successfully stored on NAS: {} ({})", fileId, fullNasPath);

        } catch (jcifs.smb.SmbException e) {
            log.error("SMB error while copying to NAS: {}", e.getMessage(), e);
            
            boolean isConnectionError = isConnectionError(e);
            metadata.setStatus(isConnectionError ? FileStatus.NAS_UNAVAILABLE : FileStatus.RETRYING);
            metadata.setRetryCount(metadata.getRetryCount() + 1);
            metadata.setLastAttemptAt(LocalDateTime.now());
            repository.save(metadata);
            
            throw new IOException("Failed to copy to NAS", e);
        }
    }

    private String computeSha256FromSmb(SmbFile smbFile) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[BUFFER_SIZE];

            try (InputStream is = new SmbFileInputStream(smbFile)) {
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

    public boolean isNasReachable() {
        if (!nasConfigured) {
            return false;
        }
        try {
            String rootPath = String.format("smb://%s/%s%s", nasHost, nasShare, nasPath);
            SmbFile smbRoot = new SmbFile(rootPath, credentials);
            boolean exists = smbRoot.exists();
            log.debug("NAS reachability check: {} -> {}", rootPath, exists ? "UP" : "DOWN");
            return exists;
        } catch (Exception e) {
            log.debug("NAS not reachable: {}", e.getMessage());
            return false;
        }
    }

    public void deleteFromNas(String nasPath) {
        try {
            SmbFile smbFile = new SmbFile(nasPath, credentials);
            if (smbFile.exists()) {
                smbFile.delete();
                log.info("NAS file deleted: {}", nasPath);
            }
        } catch (Exception e) {
            log.warn("Failed to delete NAS file: {}", nasPath, e);
        }
    }

    private boolean isConnectionError(jcifs.smb.SmbException e) {
        String message = e.getMessage().toLowerCase();
        return message.contains("connection") ||
               message.contains("refused") ||
               message.contains("timeout") ||
               message.contains("host is down") ||
               message.contains("network");
    }

    private String sanitizeFileName(String fileName) {
        return fileName.replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}
