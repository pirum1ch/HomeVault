package com.homevault.service;

import com.homevault.entity.FileMetadataEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class AsyncTransferService {

    private static final Logger log = LoggerFactory.getLogger(AsyncTransferService.class);

    private final NasStorageService nasStorageService;

    public AsyncTransferService(NasStorageService nasStorageService) {
        this.nasStorageService = nasStorageService;
    }

    @Async
    public void processPendingFile(FileMetadataEntity metadata) {
        String fileId = metadata.getId();
        log.info("Starting async transfer for file: {}", fileId);

        try {
            nasStorageService.copyToNas(metadata);
            log.info("Async transfer completed for file: {}", fileId);
        } catch (Exception e) {
            log.error("Async transfer failed for file {}: {}", fileId, e.getMessage(), e);
        }
    }
}
