package com.homevault.controller;

import com.homevault.service.NasHealthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/health")
public class HealthController {

    private final NasHealthService nasHealthService;

    public HealthController(NasHealthService nasHealthService) {
        this.nasHealthService = nasHealthService;
    }

    @GetMapping
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "UP"));
    }

    @GetMapping("/nas")
    public ResponseEntity<Map<String, String>> nasHealth() {
        boolean available = nasHealthService.isNasAvailable();
        String status = available ? "UP" : "DOWN";
        return ResponseEntity.ok(Map.of("status", status));
    }
}
