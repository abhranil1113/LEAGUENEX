package com.leaguenex.common.storage;

import org.springframework.core.io.Resource;

public interface FileStorageService {
    void store(String storageKey, byte[] content);
    Resource loadAsResource(String storageKey);
    void delete(String storageKey);
}
