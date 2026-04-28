package com.homevault.service;

import com.homevault.dto.NasItemDto;
import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import com.homevault.entity.NasConnectionEntity;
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

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

public class SmbNasStorageProvider implements NasStorageProvider {

    private static final Logger log = LoggerFactory.getLogger(SmbNasStorageProvider.class);
    private static final int BUFFER_SIZE = 8192;

    private final String providerId;
    private final String nasHost;
    private final String nasShare;
    private final String nasPath;
    private CIFSContext credentials;
    private boolean nasConfigured = false;
    private final FileMetadataRepository repository;

    public SmbNasStorageProvider(NasConnectionEntity connection, FileMetadataRepository repository) {
        this.providerId = connection.getId();
        this.nasHost = connection.getHost();
        this.nasShare = connection.getShare();
        this.nasPath = connection.getPath() != null && !connection.getPath().isBlank()
                ? connection.getPath() : "/";
        this.repository = repository;

        try {
            PropertyConfiguration config = new PropertyConfiguration(new Properties());
            BaseContext baseContext = new BaseContext(config);

            String username = connection.getUsername();
            String password = connection.getPassword();

            if (username != null && !username.isEmpty() && password != null && !password.isEmpty()) {
                NtlmPasswordAuthentication auth = new NtlmPasswordAuthentication(
                        baseContext, "", username, password);
                this.credentials = baseContext.withCredentials(auth);
                this.nasConfigured = true;
                log.info("SMB provider configured: smb://{}/{}{} [id={}]", nasHost, nasShare, nasPath, providerId);
            } else {
                log.warn("SMB credentials not configured for connection {} — SMB operations disabled", providerId);
            }
        } catch (Exception e) {
            log.warn("Failed to initialize SMB provider {}: {}", providerId, e.getMessage());
            this.nasConfigured = false;
        }
    }

    @Override
    public String getProviderId() {
        return providerId;
    }

    @Override
    public void copyToNas(FileMetadataEntity metadata) throws IOException {
        if (!nasConfigured) {
            log.warn("NAS not configured — marking file as STORED_ON_NAS (simulation mode)");
            metadata.setStatus(FileStatus.STORED_ON_NAS);
            metadata.setNasPath("simulated/" + metadata.getId());
            metadata.setLastAttemptAt(LocalDateTime.now());
            repository.save(metadata);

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

        String nasFileName = fileId + "_" + sanitizeFileName(originalName);
        String fullNasPath = String.format("smb://%s/%s%s/%s", nasHost, nasShare, nasPath, nasFileName);

        log.info("Copying file to NAS: {} -> {}", bufferPath, fullNasPath);

        try {
            SmbFile smbFile = new SmbFile(fullNasPath, credentials);

            try (SmbFileOutputStream out = new SmbFileOutputStream(smbFile)) {
                Files.copy(bufferPath, out);
            }

            String nasChecksum = computeSha256FromSmb(smbFile);
            String expectedChecksum = metadata.getChecksumSha256();

            if (!nasChecksum.equals(expectedChecksum)) {
                log.error("Checksum mismatch for file {}. Expected: {}, Got: {}",
                        fileId, expectedChecksum, nasChecksum);
                try {
                    smbFile.delete();
                } catch (Exception e) {
                    log.warn("Failed to delete corrupted file from NAS: {}", fullNasPath);
                }
                metadata.setStatus(FileStatus.RETRYING);
                metadata.setRetryCount(metadata.getRetryCount() + 1);
                metadata.setLastAttemptAt(LocalDateTime.now());
                repository.save(metadata);
                throw new IOException("Checksum verification failed");
            }

            metadata.setStatus(FileStatus.STORED_ON_NAS);
            metadata.setNasPath(fullNasPath);
            metadata.setLastAttemptAt(LocalDateTime.now());
            repository.save(metadata);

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

    @Override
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

    @Override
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

    @Override
    public List<NasItemDto> listDirectory(String path) throws Exception {
        if (!nasConfigured) return Collections.emptyList();
        String dirPath = path == null || path.isBlank() ? "/" : path;
        if (!dirPath.endsWith("/")) dirPath = dirPath + "/";
        String url = String.format("smb://%s/%s%s", nasHost, nasShare, dirPath);
        SmbFile dir = new SmbFile(url, credentials);
        SmbFile[] entries = dir.listFiles();
        if (entries == null) return Collections.emptyList();
        final String finalDirPath = dirPath;
        return Arrays.stream(entries)
                .filter(f -> !f.getName().equalsIgnoreCase("Thumbs.db"))
                .map(f -> {
                    String name = f.getName().replaceAll("/$", "");
                    boolean isDir = f.getName().endsWith("/");
                    long size = 0;
                    long modifiedMs = 0;
                    try { size = isDir ? 0 : f.length(); } catch (Exception ignored) {}
                    try { modifiedMs = f.lastModified(); } catch (Exception ignored) {}
                    return new NasItemDto(name, finalDirPath + name, isDir, size,
                            Instant.ofEpochMilli(modifiedMs));
                })
                .collect(Collectors.toList());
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
