package com.homevault.service;

import com.homevault.entity.NasConnectionEntity;

public interface NasStorageProviderFactory {
    NasStorageProvider create(NasConnectionEntity connection);
}
