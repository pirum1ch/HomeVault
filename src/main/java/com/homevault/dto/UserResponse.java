package com.homevault.dto;

import com.homevault.entity.UserEntity;
import com.homevault.entity.UserRole;

import java.time.LocalDateTime;

public record UserResponse(
        String id,
        String name,
        String username,
        UserRole role,
        LocalDateTime createdAt,
        boolean enabled
) {
    public static UserResponse from(UserEntity entity) {
        return new UserResponse(
                entity.getId(),
                entity.getName(),
                entity.getUsername(),
                entity.getRole(),
                entity.getCreatedAt(),
                entity.isEnabled()
        );
    }
}
