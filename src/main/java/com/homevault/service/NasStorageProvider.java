package com.homevault.service;

import com.homevault.entity.FileMetadataEntity;

import java.io.IOException;

public interface NasStorageProvider {
    void copyToNas(FileMetadataEntity metadata) throws IOException;
    boolean isNasReachable();
    void deleteFromNas(String nasPath);
    String getProviderId();
}
