package com.homevault.entity;

public enum FileStatus {
    PENDING,
    STORED_ON_NAS,
    RETRYING,
    NAS_UNAVAILABLE,
    FAILED
}
