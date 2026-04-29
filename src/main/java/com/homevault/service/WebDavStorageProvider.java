package com.homevault.service;

import com.github.sardine.DavResource;
import com.github.sardine.Sardine;
import com.github.sardine.SardineFactory;
import com.homevault.dto.NasItemDto;
import com.homevault.entity.FileStatus;
import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.NasConnectionEntity;
import com.homevault.repository.FileMetadataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class WebDavStorageProvider implements NasStorageProvider {

    private static final Logger log = LoggerFactory.getLogger(WebDavStorageProvider.class);

    private final String providerId;
    private final String baseUrl;
    private final String remotePath;
    private final Sardine sardine;
    private final FileMetadataRepository repository;

    public WebDavStorageProvider(NasConnectionEntity connection, FileMetadataRepository repository) {
        this.providerId = connection.getId();
        this.baseUrl = normalizeTrailingSlash(connection.getHost());
        // Treat "/" and blank as "no sub-path" to prevent double-slash in URLs
        String rawPath = connection.getPath();
        this.remotePath = (rawPath != null && !rawPath.isBlank() && !rawPath.equals("/")) ? rawPath : "";
        this.repository = repository;
        this.sardine = SardineFactory.begin(connection.getUsername(), connection.getPassword());
        log.info("WebDAV provider configured: {}{} [id={}]", baseUrl, remotePath, providerId);
        ensureRemotePathExists();
    }

    private void ensureRemotePathExists() {
        if (remotePath.isEmpty()) return;
        String dirUrl = buildUrl(null);
        try {
            if (!sardine.exists(dirUrl)) {
                sardine.createDirectory(dirUrl);
                log.info("Created WebDAV directory: {}", dirUrl);
            }
        } catch (Exception e) {
            log.warn("Could not ensure WebDAV directory exists ({}): {}", dirUrl, e.getMessage());
        }
    }

    private static String normalizeTrailingSlash(String url) {
        if (url == null || url.isBlank()) return "";
        return url.endsWith("/") ? url : url + "/";
    }

    private String encodePathSegments(String path) {
        if (path == null || path.isEmpty()) return "";
        return Arrays.stream(path.split("/", -1))
                .map(segment -> URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20"))
                .collect(Collectors.joining("/"));
    }

    private String buildUrl(String subPath) {
        String encoded = baseUrl + encodePathSegments(remotePath);
        if (!encoded.endsWith("/")) encoded += "/";
        if (subPath == null || subPath.isBlank() || subPath.equals("/")) {
            return encoded;
        }
        String clean = subPath.startsWith("/") ? subPath.substring(1) : subPath;
        return encoded + encodePathSegments(clean);
    }

    @Override
    public String getProviderId() {
        return providerId;
    }

    @Override
    public void copyToNas(FileMetadataEntity metadata) throws IOException {
        String fileName = metadata.getId() + "_" + sanitizeFileName(metadata.getOriginalName());
        String url = buildUrl(fileName);
        Path bufferPath = Paths.get(metadata.getBufferPath());

        log.info("Uploading to WebDAV: {} -> {}", bufferPath, url);

        // Use File (repeatable entity) so Apache HttpClient can retry on transient failures
        String contentType = metadata.getMimeType() != null ? metadata.getMimeType() : "application/octet-stream";
        try {
            sardine.put(url, bufferPath.toFile(), contentType);
        } catch (IOException e) {
            log.error("WebDAV upload failed for {}: {}", metadata.getId(), e.getMessage(), e);
            if (e instanceof java.io.FileNotFoundException) {
                try {
                    if (sardine.exists(url)) {
                        log.warn("Buffer missing but file exists on WebDAV — marking as stored: {}", metadata.getId());
                        metadata.setStatus(FileStatus.STORED_ON_NAS);
                        metadata.setNasPath(url);
                        metadata.setLastAttemptAt(LocalDateTime.now());
                        repository.save(metadata);
                        return;
                    }
                } catch (Exception ignored) {}
            }
            metadata.setStatus(FileStatus.RETRYING);
            metadata.setRetryCount(metadata.getRetryCount() + 1);
            metadata.setLastAttemptAt(LocalDateTime.now());
            repository.save(metadata);
            throw e;
        }

        metadata.setStatus(FileStatus.STORED_ON_NAS);
        metadata.setNasPath(url);
        metadata.setLastAttemptAt(LocalDateTime.now());
        repository.save(metadata);

        try {
            Files.delete(bufferPath);
            log.info("Buffer file deleted after WebDAV upload: {}", bufferPath);
        } catch (IOException e) {
            log.warn("Failed to delete buffer file: {}", bufferPath, e);
        }

        log.info("File stored on WebDAV: {} [{}]", metadata.getId(), url);
    }

    @Override
    public boolean isNasReachable() {
        try {
            boolean exists = sardine.exists(buildUrl(null));
            log.debug("WebDAV reachability: {} -> {}", buildUrl(null), exists ? "UP" : "DOWN");
            return exists;
        } catch (Exception e) {
            log.debug("WebDAV not reachable: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public void deleteFromNas(String nasPath) {
        try {
            sardine.delete(nasPath);
            log.info("WebDAV file deleted: {}", nasPath);
        } catch (Exception e) {
            log.warn("Failed to delete from WebDAV: {}", nasPath, e);
        }
    }

    @Override
    public List<NasItemDto> listDirectory(String path) throws Exception {
        String url = buildUrl(path);
        if (!url.endsWith("/")) url += "/";

        log.debug("Listing WebDAV directory: {}", url);
        List<DavResource> resources = sardine.list(url);

        final String itemBasePath = (path == null || path.isBlank() || path.equals("/")) ? "/" : path;
        return resources.stream()
                .skip(1)
                .map(r -> {
                    String name = r.getName();
                    boolean isDir = r.isDirectory();
                    long size = r.getContentLength() != null ? r.getContentLength() : 0;
                    Instant modified = r.getModified() != null
                            ? r.getModified().toInstant() : Instant.now();
                    String itemPath = itemBasePath.endsWith("/")
                            ? itemBasePath + name : itemBasePath + "/" + name;
                    return new NasItemDto(name, itemPath, isDir, size, modified);
                })
                .collect(Collectors.toList());
    }

    private String sanitizeFileName(String fileName) {
        return fileName.replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}
