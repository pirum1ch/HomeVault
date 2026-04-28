package com.homevault.controller;

import com.homevault.dto.NasConnectionCreateRequest;
import com.homevault.dto.NasConnectionResponse;
import com.homevault.dto.NasConnectionUpdateRequest;
import com.homevault.entity.NasConnectionEntity;
import com.homevault.service.NasConnectionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/nas/connections")
public class NasConnectionController {

    private final NasConnectionService service;

    public NasConnectionController(NasConnectionService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<NasConnectionResponse>> list() {
        List<NasConnectionResponse> result = service.findAll().stream()
                .map(NasConnectionResponse::from)
                .toList();
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{id}")
    public ResponseEntity<NasConnectionResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(NasConnectionResponse.from(service.findById(id)));
    }

    @PostMapping
    public ResponseEntity<NasConnectionResponse> create(@Valid @RequestBody NasConnectionCreateRequest request) {
        NasConnectionEntity created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();
        return ResponseEntity.created(location).body(NasConnectionResponse.from(created));
    }

    @PutMapping("/{id}")
    public ResponseEntity<NasConnectionResponse> update(@PathVariable String id,
                                                        @Valid @RequestBody NasConnectionUpdateRequest request) {
        return ResponseEntity.ok(NasConnectionResponse.from(service.update(id, request)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<NasConnectionResponse> activate(@PathVariable String id) {
        return ResponseEntity.ok(NasConnectionResponse.from(service.activate(id)));
    }

    // POST because testing a connection opens a real SMB socket — not idempotent/safe
    @PostMapping("/{id}/test")
    public ResponseEntity<Map<String, Object>> test(@PathVariable String id) {
        boolean reachable = service.test(id);
        return ResponseEntity.ok(Map.of("reachable", reachable, "connectionId", id));
    }
}
