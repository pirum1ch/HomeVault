package com.homevault.config;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FlywayConfig {

    /**
     * Repair clears any failed-migration records from flyway_schema_history before
     * retrying. This makes re-deployment safe when a previous migration was interrupted
     * (e.g. the nas_connections table already existed from a Hibernate-managed deploy).
     * repair() is a no-op when there are no failed migrations.
     */
    @Bean
    public FlywayMigrationStrategy repairAndMigrate() {
        return flyway -> {
            flyway.repair();
            flyway.migrate();
        };
    }
}
