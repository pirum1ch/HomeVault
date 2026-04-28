package com.homevault.controller;

import com.homevault.dto.NasItemDto;
import com.homevault.service.NasConnectionManager;
import com.homevault.service.NasStorageProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/nas")
public class NasBrowseController {

    private static final Logger log = LoggerFactory.getLogger(NasBrowseController.class);

    private final NasConnectionManager connectionManager;

    public NasBrowseController(NasConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @GetMapping("/browse")
    public ResponseEntity<List<NasItemDto>> browse(
            @RequestParam(defaultValue = "/") String path) {
        NasStorageProvider provider = connectionManager.getActiveProvider();
        if (provider == null) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        try {
            return ResponseEntity.ok(provider.listDirectory(path));
        } catch (Exception e) {
            log.warn("NAS browse failed for path {}: {}", path, e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "NAS browse failed: " + e.getMessage());
        }
    }
}
