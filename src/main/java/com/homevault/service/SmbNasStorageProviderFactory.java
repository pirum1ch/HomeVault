package com.homevault.service;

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
        return new SmbNasStorageProvider(connection, repository);
    }
}
