package com.homevault.dto;

import java.time.LocalDateTime;

public record UserStatsResponse(
        long fileCount,
        long totalSizeBytes,
        LocalDateTime lastActivity
) {
}
