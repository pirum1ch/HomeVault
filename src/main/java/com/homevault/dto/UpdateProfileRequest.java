package com.homevault.dto;

import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(min = 1, max = 255)
        String name,

        @Size(min = 6, max = 255)
        String password
) {
}
