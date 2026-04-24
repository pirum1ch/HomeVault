package com.homevault.service;

import com.homevault.repository.FileMetadataRepository;
import com.homevault.repository.NasConnectionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class NasConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(NasConnectionManager.class);

    private final NasConnectionRepository connectionRepository;
    private final FileMetadataRepository fileMetadataRepository;

    private volatile NasStorageProvider activeProvider = null;

    public NasConnectionManager(NasConnectionRepository connectionRepository,
                                FileMetadataRepository fileMetadataRepository) {
        this.connectionRepository = connectionRepository;
        this.fileMetadataRepository = fileMetadataRepository;
    }

    public NasStorageProvider getActiveProvider() {
        return activeProvider;
    }

    public synchronized void reload() {
        connectionRepository.findByActiveTrue().ifPresentOrElse(
                conn -> {
                    activeProvider = new SmbNasStorageProvider(conn, fileMetadataRepository);
                    log.info("Active NAS provider loaded: {} [id={}]", conn.getName(), conn.getId());
                },
                () -> {
                    activeProvider = null;
                    log.info("No active NAS connection — provider is null");
                }
        );
    }
}
