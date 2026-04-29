package com.homevault.controller;

import com.homevault.dto.FileListResponse;
import com.homevault.dto.PagedResponse;
import com.homevault.entity.FileMetadataEntity;
import com.homevault.repository.FileMetadataRepository;
import com.homevault.service.NasConnectionManager;
import com.homevault.service.NasStorageProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private static final Logger log = LoggerFactory.getLogger(FileController.class);
    private static final long PREVIEW_MAX_BYTES = 64 * 1024;
    private static final int MAX_PAGE_SIZE = 100;

    private final FileMetadataRepository repository;
    private final NasConnectionManager nasConnectionManager;

    public FileController(FileMetadataRepository repository, NasConnectionManager nasConnectionManager) {
        this.repository = repository;
        this.nasConnectionManager = nasConnectionManager;
    }

    @GetMapping
    public ResponseEntity<PagedResponse<FileListResponse>> getAllFiles(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            Authentication authentication) {

        size = Math.min(size, MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<FileMetadataEntity> filePage;
        if (isAdmin(authentication)) {
            filePage = repository.findAll(pageable);
        } else {
            filePage = repository.findByOwnerUsername(authentication.getName(), pageable);
        }

        return ResponseEntity.ok(PagedResponse.from(filePage, this::toResponse));
    }

    @GetMapping("/{id}")
    public ResponseEntity<FileListResponse> getFileById(@PathVariable String id,
                                                        Authentication authentication) {
        Optional<FileMetadataEntity> entityOpt = resolveAccessibleFile(id, authentication);
        if (entityOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(toResponse(entityOpt.get()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFile(@PathVariable String id, Authentication authentication) {
        Optional<FileMetadataEntity> entityOpt = resolveAccessibleFile(id, authentication);
        if (entityOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var entity = entityOpt.get();
        try {
            if (entity.getNasPath() != null && !entity.getNasPath().isEmpty()) {
                NasStorageProvider provider = nasConnectionManager.getActiveProvider();
                if (provider != null) {
                    provider.deleteFromNas(entity.getNasPath());
                    log.info("File deleted from NAS: {}", entity.getNasPath());
                } else {
                    log.warn("No active NAS provider — skipping NAS deletion for: {}", entity.getNasPath());
                }
            }

            Path bufferPath = Paths.get(entity.getBufferPath());
            if (Files.exists(bufferPath)) {
                Files.delete(bufferPath);
                log.info("Buffer file deleted: {}", bufferPath);
            }

            repository.deleteById(id);
            log.info("File metadata deleted: {} (by user: {})", id, authentication.getName());

            return ResponseEntity.noContent().build();
        } catch (IOException e) {
            log.error("Failed to delete file: {}", id, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/{id}/preview")
    public ResponseEntity<byte[]> previewFile(@PathVariable String id,
                                              @RequestParam(defaultValue = "false") boolean download,
                                              Authentication authentication) {
        Optional<FileMetadataEntity> entityOpt = resolveAccessibleFile(id, authentication);
        if (entityOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var entity = entityOpt.get();

        try {
            Path filePath = Paths.get(entity.getBufferPath());
            if (!Files.exists(filePath)) {
                return ResponseEntity.notFound().build();
            }

            if (download) {
                byte[] content = Files.readAllBytes(filePath);
                String disposition = "attachment; filename=\"" + entity.getOriginalName() + "\"";
                return ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .body(content);
            }

            String mimeType = entity.getMimeType();

            if (mimeType.startsWith("image/")) {
                byte[] content = Files.readAllBytes(filePath);
                return ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .contentType(MediaType.parseMediaType(mimeType))
                        .body(content);

            } else if (isTextFile(mimeType)) {
                byte[] allBytes = Files.readAllBytes(filePath);
                int length = (int) Math.min(allBytes.length, PREVIEW_MAX_BYTES);
                byte[] previewBytes = new byte[length];
                System.arraycopy(allBytes, 0, previewBytes, 0, length);
                return ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .contentType(MediaType.TEXT_PLAIN)
                        .body(previewBytes);

            } else {
                return ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(("File type: " + mimeType).getBytes());
            }

        } catch (IOException e) {
            log.error("Failed to preview file: {}", id, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    private Optional<FileMetadataEntity> resolveAccessibleFile(String id, Authentication authentication) {
        if (isAdmin(authentication)) {
            return repository.findById(id);
        }
        return repository.findByIdAndOwnerUsername(id, authentication.getName());
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    private boolean isTextFile(String mimeType) {
        return mimeType.startsWith("text/") ||
               mimeType.equals("application/json") ||
               mimeType.equals("application/xml") ||
               mimeType.equals("application/javascript") ||
               mimeType.contains("markdown");
    }

    private FileListResponse toResponse(FileMetadataEntity entity) {
        return new FileListResponse(
                entity.getId(),
                entity.getOriginalName(),
                entity.getSize(),
                entity.getMimeType(),
                entity.getStatus().toString(),
                entity.getCreatedAt(),
                entity.getNasPath(),
                entity.getDirectory()
        );
    }
}
