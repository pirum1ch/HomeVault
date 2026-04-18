# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

HomeVault is a Spring Boot 3.2.3 / Java 17 REST API for securely uploading files to a NAS device over SMB/CIFS. Files are buffered locally, transferred asynchronously, verified via SHA-256, and retried with exponential backoff on failure. Authentication is JWT-based with a single admin user.

## Commands

### Build & Run
```bash
mvn clean package -DskipTests       # Build JAR
mvn spring-boot:run -Dspring.profiles.active=local  # Run with H2 (dev)
mvn spring-boot:run -Dspring.profiles.active=internet  # Run with PostgreSQL (prod)
```

### Test
```bash
mvn test                                        # Run all tests
mvn test -Dtest=BufferStorageServiceTest        # Run a single test class
mvn test -Dtest=BufferStorageServiceTest#methodName  # Run a single test method
```

### Docker
```bash
docker-compose -f docker-compose-local.yml up -d   # Local dev (H2, no external DB)
docker-compose up -d                                # Production (PostgreSQL)
```

Test results land in `target/surefire-reports/`.

## Architecture

### Profiles
- **local**: H2 in-memory DB, H2 console at `/h2-console`, debug logging
- **internet**: PostgreSQL 15, HTTPS on port 8443, file-based logging

### File Lifecycle
```
POST /api/upload
  → BufferStorageService (saves to ./upload_buffer, computes SHA-256) → status: PENDING
  → AsyncTransferService (@Async) → NasStorageService (SMB copy + verify)
  → status: STORED_ON_NAS (success) | RETRYING / NAS_UNAVAILABLE (failure)
  → RetryScheduler (exponential backoff: 30s initial, 2× multiplier, 900s max)
```

On application startup, `StartupRecoveryService` re-queues any files stuck in `PENDING` or `RETRYING` state from a previous crash.

### Layer Structure
| Layer | Package | Purpose |
|---|---|---|
| Controllers | `controller/` | REST endpoints (auth, upload, files, health) |
| Services | `service/` | Business logic: buffer, async transfer, NAS, health, recovery |
| Scheduler | `scheduler/` | `RetryScheduler` — periodic exponential-backoff retry |
| Security | `security/` | JWT filter, `JwtUtil`, `SecurityConfig`, `CustomUserDetailsService` |
| Data | `entity/`, `repository/` | `FileMetadataEntity` (JPA), `FileMetadataRepository` |
| DTOs | `dto/` | Request/response objects |
| Config | `config/` | `AsyncConfig` (thread pool), Spring Security wiring |

### Security
- Stateless JWT (HMAC-SHA256, 24-hour expiration)
- All `/api/**` endpoints require `Authorization: Bearer <token>`
- Public: `POST /api/auth/login`, `GET /health`, `GET /health/nas`
- Single admin user; credentials are BCrypt-hashed (strength 12) and come from `APP_ADMIN_USERNAME` / `APP_ADMIN_PASSWORD` env vars

### Key Environment Variables
| Variable | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `local` or `internet` |
| `JWT_SECRET` | Base64-encoded HMAC key (≥256 bits) |
| `NAS_HOST`, `NAS_SHARE`, `NAS_USER`, `NAS_PASS` | SMB connection |
| `APP_ADMIN_USERNAME`, `APP_ADMIN_PASSWORD` | Admin credentials |
| `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASS` | PostgreSQL (internet profile only) |
| `BUFFER_DIR` | Local upload buffer directory (default: `./upload_buffer`) |

### Tests
Six integration/unit test classes using `@SpringBootTest` with embedded H2:
- `BufferStorageServiceTest` — file storage, SHA-256, naming, deletion
- `JwtUtilTest` — token generation, validation, expiration
- `AuthControllerIntegrationTest` — login scenarios
- `FileControllerIntegrationTest` — upload, list, get, delete, preview
- `HealthControllerIntegrationTest` — health endpoints
- `SecurityIntegrationTest` — endpoint protection rules
