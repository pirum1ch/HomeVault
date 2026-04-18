package com.homevault.config;

import com.homevault.dto.CreateUserRequest;
import com.homevault.entity.UserRole;
import com.homevault.repository.UserRepository;
import com.homevault.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class AdminUserInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminUserInitializer.class);

    @Value("${app.admin.username:admin}")
    private String adminUsername;

    @Value("${app.admin.password:admin}")
    private String adminPassword;

    private final UserRepository userRepository;
    private final UserService userService;

    public AdminUserInitializer(UserRepository userRepository, UserService userService) {
        this.userRepository = userRepository;
        this.userService = userService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRole(UserRole.ADMIN)) {
            log.info("Admin user already exists, skipping initialization");
            return;
        }

        log.info("No admin user found, creating default admin: {}", adminUsername);
        userService.createUser(new CreateUserRequest(
                "Administrator",
                adminUsername,
                adminPassword,
                UserRole.ADMIN
        ));
        log.info("Default admin user created: {}", adminUsername);
    }
}
