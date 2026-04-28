package com.homevault.service;

import com.homevault.repository.NasConnectionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class NasConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(NasConnectionManager.class);

    private final NasConnectionRepository connectionRepository;
    private final NasStorageProviderFactory providerFactory;

    private volatile NasStorageProvider activeProvider = null;

    public NasConnectionManager(NasConnectionRepository connectionRepository,
                                NasStorageProviderFactory providerFactory) {
        this.connectionRepository = connectionRepository;
        this.providerFactory = providerFactory;
    }

    public NasStorageProvider getActiveProvider() {
        return activeProvider;
    }

    public synchronized void reload() {
        connectionRepository.findByActiveTrue().ifPresentOrElse(
                conn -> {
                    activeProvider = providerFactory.create(conn);
                    log.info("Active NAS provider loaded: {} [id={}]", conn.getName(), conn.getId());
                },
                () -> {
                    activeProvider = null;
                    log.info("No active NAS connection — provider is null");
                }
        );
    }
}
