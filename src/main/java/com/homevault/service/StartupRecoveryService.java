package com.homevault.service;

import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import com.homevault.repository.FileMetadataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Order(2)
public class StartupRecoveryService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupRecoveryService.class);

    private final FileMetadataRepository repository;
    private final AsyncTransferService asyncTransferService;

    public StartupRecoveryService(FileMetadataRepository repository,
                                  AsyncTransferService asyncTransferService) {
        this.repository = repository;
        this.asyncTransferService = asyncTransferService;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("Running startup recovery for pending files...");

        List<FileStatus> pendingStatuses = List.of(
                FileStatus.PENDING,
                FileStatus.RETRYING,
                FileStatus.NAS_UNAVAILABLE
        );

        List<FileMetadataEntity> pendingFiles = repository.findByStatusIn(pendingStatuses);

        if (pendingFiles.isEmpty()) {
            log.info("No pending files to recover");
            return;
        }

        log.info("Found {} pending files to recover", pendingFiles.size());

        for (FileMetadataEntity file : pendingFiles) {
            log.info("Scheduling recovery for file: {} ({})", file.getId(), file.getStatus());
            asyncTransferService.processPendingFile(file);
        }
    }
}
