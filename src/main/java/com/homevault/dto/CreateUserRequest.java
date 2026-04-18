package com.homevault.dto;

import com.homevault.entity.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank(message = "Name is required")
        @Size(min = 1, max = 255)
        String name,

        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 100)
        String username,

        @NotBlank(message = "Password is required")
        @Size(min = 6, max = 255)
        String password,

        @NotNull(message = "Role is required")
        UserRole role
) {
}
