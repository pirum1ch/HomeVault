package com.homevault.service;

import com.homevault.dto.NasItemDto;
import com.homevault.entity.FileMetadataEntity;

import java.io.IOException;
import java.util.List;

public interface NasStorageProvider {
    void copyToNas(FileMetadataEntity metadata) throws IOException;
    boolean isNasReachable();
    void deleteFromNas(String nasPath);
    String getProviderId();
    List<NasItemDto> listDirectory(String path) throws Exception;
}
