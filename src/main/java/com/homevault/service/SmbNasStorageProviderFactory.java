package com.homevault.service;

import com.homevault.entity.ConnectionType;
import com.homevault.entity.NasConnectionEntity;
import com.homevault.repository.FileMetadataRepository;
import org.springframework.stereotype.Component;

@Component
public class SmbNasStorageProviderFactory implements NasStorageProviderFactory {

    private final FileMetadataRepository repository;

    public SmbNasStorageProviderFactory(FileMetadataRepository repository) {
        this.repository = repository;
    }

    @Override
    public NasStorageProvider create(NasConnectionEntity connection) {
        ConnectionType type = connection.getType() != null ? connection.getType() : ConnectionType.SMB;
        return switch (type) {
            case SMB -> new SmbNasStorageProvider(connection, repository);
            case WEBDAV -> new WebDavStorageProvider(connection, repository);
        };
    }
}
