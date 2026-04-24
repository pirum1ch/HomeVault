package com.homevault.config;

import com.homevault.dto.NasConnectionCreateRequest;
import com.homevault.entity.NasConnectionEntity;
import com.homevault.repository.NasConnectionRepository;
import com.homevault.service.NasConnectionManager;
import com.homevault.service.NasConnectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class NasConnectionInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(NasConnectionInitializer.class);

    @Value("${nas.smb.host:}")
    private String host;

    @Value("${nas.smb.share:}")
    private String share;

    @Value("${nas.smb.username:}")
    private String username;

    @Value("${nas.smb.password:}")
    private String password;

    @Value("${nas.smb.path:/}")
    private String path;

    private final NasConnectionRepository repository;
    private final NasConnectionService service;
    private final NasConnectionManager manager;

    public NasConnectionInitializer(NasConnectionRepository repository,
                                    NasConnectionService service,
                                    NasConnectionManager manager) {
        this.repository = repository;
        this.service = service;
        this.manager = manager;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            log.info("NAS connections already exist, skipping initialization");
            manager.reload();
            return;
        }

        if (host == null || host.isBlank()) {
            log.info("NAS_HOST not configured, skipping NAS connection seed");
            return;
        }

        log.info("Seeding initial NAS connection from environment: {}", host);
        NasConnectionCreateRequest request = new NasConnectionCreateRequest(
                "Default", host, share, username, password, path
        );
        NasConnectionEntity created = service.create(request);
        service.activate(created.getId());
        log.info("Initial NAS connection seeded and activated [id={}]", created.getId());
    }
}
