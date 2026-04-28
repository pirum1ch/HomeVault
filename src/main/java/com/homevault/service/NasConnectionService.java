package com.homevault.service;

import com.homevault.dto.NasConnectionCreateRequest;
import com.homevault.dto.NasConnectionUpdateRequest;
import com.homevault.entity.ConnectionType;
import com.homevault.entity.NasConnectionEntity;
import com.homevault.repository.NasConnectionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@Transactional
public class NasConnectionService {

    private static final Logger log = LoggerFactory.getLogger(NasConnectionService.class);

    private final NasConnectionRepository repository;
    private final NasConnectionManager manager;
    private final NasStorageProviderFactory providerFactory;

    public NasConnectionService(NasConnectionRepository repository,
                                NasConnectionManager manager,
                                NasStorageProviderFactory providerFactory) {
        this.repository = repository;
        this.manager = manager;
        this.providerFactory = providerFactory;
    }

    @Transactional(readOnly = true)
    public List<NasConnectionEntity> findAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public NasConnectionEntity findById(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "NAS connection not found: " + id));
    }

    public NasConnectionEntity create(NasConnectionCreateRequest request) {
        if (repository.existsByName(request.name())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "NAS connection with name '" + request.name() + "' already exists");
        }
        ConnectionType type = request.type() != null ? request.type() : ConnectionType.SMB;
        if (type == ConnectionType.SMB && (request.share() == null || request.share().isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "share is required for SMB connections");
        }
        NasConnectionEntity entity = new NasConnectionEntity();
        entity.setName(request.name());
        entity.setHost(request.host());
        entity.setShare(request.share());
        entity.setUsername(request.username());
        entity.setPassword(request.password());
        entity.setPath(request.path() != null && !request.path().isBlank() ? request.path() : "/");
        entity.setType(type);
        entity.setPort(request.port());
        entity.setActive(false);
        return repository.save(entity);
    }

    public NasConnectionEntity update(String id, NasConnectionUpdateRequest request) {
        NasConnectionEntity entity = findById(id);
        boolean wasActive = entity.isActive();

        if (request.name() != null && !request.name().isBlank()) {
            if (!request.name().equals(entity.getName()) && repository.existsByName(request.name())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "NAS connection with name '" + request.name() + "' already exists");
            }
            entity.setName(request.name());
        }
        if (request.host() != null && !request.host().isBlank()) entity.setHost(request.host());
        if (request.share() != null && !request.share().isBlank()) entity.setShare(request.share());
        if (request.username() != null) entity.setUsername(request.username());
        if (request.password() != null && !request.password().isBlank()) entity.setPassword(request.password());
        if (request.path() != null && !request.path().isBlank()) entity.setPath(request.path());
        if (request.type() != null) entity.setType(request.type());
        if (request.port() != null) entity.setPort(request.port());

        NasConnectionEntity saved = repository.save(entity);
        if (wasActive) manager.reload();
        return saved;
    }

    public void delete(String id) {
        NasConnectionEntity entity = findById(id);
        boolean wasActive = entity.isActive();
        repository.deleteById(id);
        if (wasActive) manager.reload();
        log.info("NAS connection deleted: {} [{}]", entity.getName(), id);
    }

    public NasConnectionEntity activate(String id) {
        NasConnectionEntity entity = findById(id);
        repository.deactivateAllExcept(id);
        entity.setActive(true);
        NasConnectionEntity saved = repository.save(entity);
        manager.reload();
        log.info("NAS connection activated: {} [{}]", entity.getName(), id);
        return saved;
    }

    public boolean test(String id) {
        NasConnectionEntity entity = findById(id);
        NasStorageProvider probe = providerFactory.create(entity);
        boolean reachable = probe.isNasReachable();
        log.info("NAS connection test [{}]: {}", id, reachable ? "reachable" : "unreachable");
        return reachable;
    }
}
