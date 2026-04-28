package com.homevault.dto;

import com.homevault.entity.NasConnectionEntity;

import java.time.LocalDateTime;

public record NasConnectionResponse(
        String id,
        String name,
        String host,
        String share,
        String username,
        String path,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static NasConnectionResponse from(NasConnectionEntity e) {
        return new NasConnectionResponse(
                e.getId(),
                e.getName(),
                e.getHost(),
                e.getShare(),
                e.getUsername(),
                e.getPath(),
                e.isActive(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }
}
