package com.homevault.config;

import com.homevault.dto.NasConnectionCreateRequest;
import com.homevault.entity.ConnectionType;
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
    private String smbHost;

    @Value("${nas.smb.share:}")
    private String smbShare;

    @Value("${nas.smb.username:}")
    private String smbUsername;

    @Value("${nas.smb.password:}")
    private String smbPassword;

    @Value("${nas.smb.path:/}")
    private String smbPath;

    @Value("${nas.webdav.url:}")
    private String webdavUrl;

    @Value("${nas.webdav.username:}")
    private String webdavUsername;

    @Value("${nas.webdav.password:}")
    private String webdavPassword;

    @Value("${nas.webdav.path:/}")
    private String webdavPath;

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

        String firstId = null;

        if (webdavUrl != null && !webdavUrl.isBlank()) {
            log.info("Seeding initial WebDAV connection: {}", webdavUrl);
            NasConnectionCreateRequest request = new NasConnectionCreateRequest(
                    "Default WebDAV", webdavUrl, null,
                    webdavUsername, webdavPassword, webdavPath,
                    ConnectionType.WEBDAV, null
            );
            NasConnectionEntity created = service.create(request);
            firstId = created.getId();
            log.info("WebDAV connection seeded [id={}]", firstId);
        }

        if (smbHost != null && !smbHost.isBlank()) {
            log.info("Seeding initial SMB connection: {}", smbHost);
            NasConnectionCreateRequest request = new NasConnectionCreateRequest(
                    "Default SMB", smbHost, smbShare,
                    smbUsername, smbPassword, smbPath,
                    ConnectionType.SMB, null
            );
            NasConnectionEntity created = service.create(request);
            if (firstId == null) firstId = created.getId();
            log.info("SMB connection seeded [id={}]", created.getId());
        }

        if (firstId == null) {
            log.info("No NAS/WebDAV seed config found, skipping connection initialization");
            return;
        }

        service.activate(firstId);
        log.info("Initial NAS connection activated [id={}]", firstId);
    }
}
