package com.homevault.scheduler;

import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import com.homevault.repository.FileMetadataRepository;
import com.homevault.service.AsyncTransferService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class RetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(RetryScheduler.class);

    private final FileMetadataRepository repository;
    private final AsyncTransferService asyncTransferService;

    private final long initialDelayMs;
    private final long maxDelayMS;
    private final int multiplier;

    public RetryScheduler(
            FileMetadataRepository repository,
            AsyncTransferService asyncTransferService,
            @Value("${nas.retry.initial-delay-ms}") long initialDelayMs,
            @Value("${nas.retry.max-delay-ms}") long maxDelayMS,
            @Value("${nas.retry.multiplier}") int multiplier) {
        this.repository = repository;
        this.asyncTransferService = asyncTransferService;
        this.initialDelayMs = initialDelayMs;
        this.maxDelayMS = maxDelayMS;
        this.multiplier = multiplier;
    }

    @Scheduled(fixedDelayString = "${nas.retry.initial-delay-ms}")
    public void processRetries() {
        log.debug("Running retry scheduler...");

        List<FileStatus> retryStatuses = List.of(
                FileStatus.RETRYING,
                FileStatus.NAS_UNAVAILABLE,
                FileStatus.PENDING
        );

        List<FileMetadataEntity> filesToRetry = repository.findByStatusIn(retryStatuses);

        for (FileMetadataEntity file : filesToRetry) {
            try {
                // Calculate delay for this retry attempt
                Duration backoff = calculateBackoff(file.getRetryCount());
                LocalDateTime nextRetryTime = file.getLastAttemptAt() != null
                        ? file.getLastAttemptAt().plus(backoff)
                        : file.getCreatedAt();

                // Check if it's time to retry
                if (LocalDateTime.now().isAfter(nextRetryTime)) {
                    log.info("Retrying file {} (attempt {}, backoff: {}s)",
                            file.getId(), file.getRetryCount() + 1, backoff.getSeconds());

                    asyncTransferService.processPendingFile(file);
                } else {
                    log.debug("File {} not ready for retry (next retry at: {})",
                            file.getId(), nextRetryTime);
                }
            } catch (Exception e) {
                log.error("Error scheduling retry for file {}: {}", file.getId(), e.getMessage(), e);
            }
        }
    }

    private Duration calculateBackoff(int retryCount) {
        long baseDelay = (long) (initialDelayMs * Math.pow(multiplier, retryCount));
        long delay = Math.min(baseDelay, maxDelayMS);
        return Duration.ofMillis(delay);
    }
}
