package com.homevault.dto;

import com.homevault.entity.ConnectionType;
import jakarta.validation.constraints.Size;

public record NasConnectionUpdateRequest(
        @Size(min = 1, max = 100) String name,
        @Size(max = 255) String host,
        @Size(max = 255) String share,
        @Size(max = 100) String username,
        @Size(max = 255) String password,
        @Size(max = 512) String path,
        ConnectionType type,
        Integer port
) {}
