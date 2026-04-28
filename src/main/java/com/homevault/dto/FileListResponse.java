package com.homevault.dto;

import java.time.LocalDateTime;

public record FileListResponse(
        String id,
        String originalName,
        long size,
        String mimeType,
        String status,
        LocalDateTime createdAt,
        String nasPath,
        String directory
) {
}
