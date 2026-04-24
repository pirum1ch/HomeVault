package com.homevault.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class NasHealthService {

    private static final Logger log = LoggerFactory.getLogger(NasHealthService.class);
    private static final Duration CACHE_TTL = Duration.ofSeconds(30);

    private final NasConnectionManager nasConnectionManager;

    private Boolean cachedStatus = null;
    private Instant lastCheckTime = null;

    public NasHealthService(NasConnectionManager nasConnectionManager) {
        this.nasConnectionManager = nasConnectionManager;
    }

    public boolean isNasAvailable() {
        // Return cached status if still valid
        if (cachedStatus != null && lastCheckTime != null) {
            Duration elapsed = Duration.between(lastCheckTime, Instant.now());
            if (elapsed.compareTo(CACHE_TTL) < 0) {
                log.debug("Returning cached NAS status: {}", cachedStatus ? "UP" : "DOWN");
                return cachedStatus;
            }
        }

        NasStorageProvider provider = nasConnectionManager.getActiveProvider();
        boolean status = provider != null && provider.isNasReachable();
        cachedStatus = status;
        lastCheckTime = Instant.now();

        log.info("NAS status check: {}", status ? "UP" : "DOWN");
        return status;
    }
}
