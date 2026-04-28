package com.homevault.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

public record NasItemDto(
        String name,
        String path,
        @JsonProperty("isDirectory") boolean isDirectory,
        long size,
        Instant modifiedAt
) {}
