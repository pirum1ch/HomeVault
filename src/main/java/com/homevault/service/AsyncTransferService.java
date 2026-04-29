package com.homevault.service;

import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import com.homevault.repository.FileMetadataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class AsyncTransferService {

    private static final Logger log = LoggerFactory.getLogger(AsyncTransferService.class);

    private final NasConnectionManager nasConnectionManager;
    private final FileMetadataRepository fileMetadataRepository;

    public AsyncTransferService(NasConnectionManager nasConnectionManager,
                                FileMetadataRepository fileMetadataRepository) {
        this.nasConnectionManager = nasConnectionManager;
        this.fileMetadataRepository = fileMetadataRepository;
    }

    @Async
    public void processPendingFile(FileMetadataEntity metadata) {
        String fileId = metadata.getId();
        log.info("Starting async transfer for file: {}", fileId);

        FileMetadataEntity fresh = fileMetadataRepository.findById(fileId).orElse(null);
        if (fresh == null || fresh.getStatus() == FileStatus.STORED_ON_NAS) {
            log.info("Skipping transfer for {}: already stored or removed", fileId);
            return;
        }

        NasStorageProvider provider = nasConnectionManager.getActiveProvider();
        if (provider == null) {
            log.warn("No active NAS connection — marking file {} as NAS_UNAVAILABLE", fileId);
            metadata.setStatus(FileStatus.NAS_UNAVAILABLE);
            metadata.setLastAttemptAt(LocalDateTime.now());
            fileMetadataRepository.save(metadata);
            return;
        }

        try {
            provider.copyToNas(metadata);
            log.info("Async transfer completed for file: {}", fileId);
        } catch (Exception e) {
            log.error("Async transfer failed for file {}: {}", fileId, e.getMessage(), e);
        }
    }
}
