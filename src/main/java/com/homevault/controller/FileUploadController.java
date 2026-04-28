package com.homevault.controller;

import com.homevault.entity.FileMetadataEntity;
import com.homevault.service.AsyncTransferService;
import com.homevault.service.BufferStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;

@RestController
@RequestMapping("/api")
public class FileUploadController {

    private static final Logger log = LoggerFactory.getLogger(FileUploadController.class);

    private final BufferStorageService bufferStorageService;
    private final AsyncTransferService asyncTransferService;

    public FileUploadController(BufferStorageService bufferStorageService,
                                AsyncTransferService asyncTransferService) {
        this.bufferStorageService = bufferStorageService;
        this.asyncTransferService = asyncTransferService;
    }

    @PostMapping("/upload")
    public ResponseEntity<?> uploadFile(@RequestParam("file") MultipartFile file,
                                        @RequestParam(value = "directory", required = false) String directory,
                                        Authentication authentication) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("File is empty");
        }

        try {
            String mimeType = file.getContentType();
            if (mimeType == null) {
                mimeType = "application/octet-stream";
            }

            String ownerUsername = authentication.getName();
            log.info("Received file upload from {}: {} (dir: {}, size: {} bytes, type: {})",
                    ownerUsername, file.getOriginalFilename(), directory, file.getSize(), mimeType);

            FileMetadataEntity metadata = bufferStorageService.storeInBufferProper(file, mimeType, ownerUsername, directory);
            asyncTransferService.processPendingFile(metadata);

            URI location = URI.create("/api/files/" + metadata.getId());
            return ResponseEntity.accepted()
                    .location(location)
                    .body(new UploadResponse(
                            metadata.getId(),
                            metadata.getOriginalName(),
                            metadata.getStatus().toString()));

        } catch (IOException e) {
            log.error("Failed to store file in buffer", e);
            return ResponseEntity.status(500).body("Failed to store file: " + e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error during file upload", e);
            return ResponseEntity.status(500).body("Internal server error");
        }
    }

    record UploadResponse(String id, String fileName, String status) {
    }
}
