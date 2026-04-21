# HomeVault - Self-Hosted NAS File Storage

A resilient file storage system for home NAS with guaranteed delivery. Files are buffered locally and asynchronously transferred to NAS with SHA-256 verification and infinite retry on failure.

## Features

- **Guaranteed Delivery**: Files are buffered locally before NAS transfer
- **SHA-256 Verification**: Every file is verified after transfer
- **Infinite Retry**: Failed transfers retry with exponential backoff
- **Crash Recovery**: Pending files are recovered after restart
- **JWT Authentication**: Secure API access per user
- **Multi-user Support**: ADMIN and USER roles with file ownership isolation
- **File Preview**: Preview images and text files
- **NAS Health Monitoring**: Real-time NAS availability checks
- **Storage Quota Management**: Buffer disk space validation

## Tech Stack

- **Backend**: Java 17, Spring Boot 3.2.3
- **Database**: H2 (dev) / PostgreSQL (prod)
- **NAS Protocol**: SMB via jcifs-ng
- **Security**: JWT (jjwt), Spring Security, BCrypt (strength 12)
- **Build**: Maven

## Quick Start

### Prerequisites

- Java 17+
- Maven 3.6+

### Run the Application

```bash
mvn spring-boot:run -Dspring.profiles.active=local
```

The application starts on `http://localhost:8080`

### Default Admin Credentials

On first startup, an admin account is created automatically from environment variables (or defaults):

| Variable | Default |
|----------|---------|
| `APP_ADMIN_USERNAME` | `admin` |
| `APP_ADMIN_PASSWORD` | `admin` |

> **Note:** Change these in production via environment variables. The admin is created only once — if no admin exists in the database.

---

## Roles

| Role | Capabilities |
|------|-------------|
| `ADMIN` | Full access: manage users, view/delete any file |
| `USER` | Upload files, view/delete own files, update own profile |

---

## API Endpoints

All endpoints except login and health require `Authorization: Bearer <token>`.

### Authentication

| Method | Path | Access | Description |
|--------|------|--------|-------------|
| POST | `/api/auth/login` | Public | Login, returns JWT token |

**Request:**
```json
{"username": "admin", "password": "admin"}
```

**Response:**
```json
{"token": "eyJhbGciOiJIUzUxMiJ9..."}
```

---

### User Management (ADMIN only)

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/admin/users` | List all users |
| GET | `/api/admin/users/{id}` | Get user by ID |
| GET | `/api/admin/users/{id}/stats` | Get user file statistics |
| POST | `/api/admin/users` | Create a new user |
| DELETE | `/api/admin/users/{id}` | Delete a user (cannot delete yourself) |

**GET `/api/admin/users/{id}/stats` — response:**
```json
{
  "fileCount": 42,
  "totalSizeBytes": 1073741824,
  "lastActivity": "2026-04-18T10:00:00"
}
```

`lastActivity` — timestamp of the user's last upload; `null` if no files exist.

**Create user — request:**
```json
{
  "name": "John Doe",
  "username": "john",
  "password": "secret123",
  "role": "USER"
}
```

**Create user — response `201 Created`:**
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "name": "John Doe",
  "username": "john",
  "role": "USER",
  "createdAt": "2026-04-18T10:00:00",
  "enabled": true
}
```

Valid values for `role`: `ADMIN`, `USER`.

---

### User Profile (authenticated user)

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/profile` | Get own profile |
| PUT | `/api/profile` | Update own name and/or password |

**Update profile — request (all fields optional):**
```json
{
  "name": "New Display Name",
  "password": "newpassword123"
}
```

---

### File Upload

| Method | Path | Access | Description |
|--------|------|--------|-------------|
| POST | `/api/upload` | Authenticated | Upload a file (returns 202 Accepted) |

**Request:** `multipart/form-data` with `file` field

**Response `202 Accepted`:**
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "fileName": "report.pdf",
  "status": "PENDING"
}
```

Header: `Location: /api/files/{id}`

---

### File Management

| Method | Path | Access | Description |
|--------|------|--------|-------------|
| GET | `/api/files` | Authenticated | List files with pagination (ADMIN: all; USER: own only) |
| GET | `/api/files/{id}` | Authenticated | Get file details |
| GET | `/api/files/{id}/preview` | Authenticated | Preview or download file |
| DELETE | `/api/files/{id}` | Authenticated | Delete file |

> USERs can only access and delete files they uploaded. Requesting another user's file returns `404`.

**GET `/api/files` — query parameters:**

| Parameter | Default | Max | Description |
|-----------|---------|-----|-------------|
| `page` | `0` | — | Page number (0-based) |
| `size` | `25` | `100` | Items per page |

Results are sorted by `createdAt` descending (newest first).

**GET `/api/files` — response:**
```json
{
  "content": [
    {
      "id": "550e8400-e29b-41d4-a716-446655440000",
      "originalName": "report.pdf",
      "size": 102400,
      "mimeType": "application/pdf",
      "status": "STORED_ON_NAS",
      "createdAt": "2026-04-18T10:00:00",
      "nasPath": "/reports/report.pdf"
    }
  ],
  "totalElements": 150,
  "totalPages": 6,
  "page": 0,
  "size": 25
}
```

**GET `/api/files/{id}/preview` — query parameters:**

| Parameter | Default | Description |
|-----------|---------|-------------|
| `download` | `false` | `true` → `Content-Disposition: attachment` (force download) |

Without `download=true`, the response is inline: images are returned with their original MIME type; text files return the first 64 KB as `text/plain`.

---

### Health Checks

| Method | Path | Access | Description |
|--------|------|--------|-------------|
| GET | `/health` | Public | Application health |
| GET | `/health/nas` | Public | NAS availability |

---

## Configuration

### Profiles

| Profile | Database | HTTPS | Use case |
|---------|----------|-------|----------|
| `local` | H2 in-memory | No | Local development |
| `internet` | PostgreSQL 15 | Yes (8443) | Production (bare-metal / reverse-proxy) |

> When running via `docker-compose`, SSL is disabled by the `SERVER_SSL_ENABLED=false` override and the app listens on port 8080. Use a reverse-proxy (nginx, Traefik) in front for TLS termination.

### Key Configuration Properties

```yaml
# NAS SMB Configuration
nas:
  smb:
    host: ${NAS_HOST:192.168.1.100}
    share: ${NAS_SHARE:files}
    username: ${NAS_USER:}
    password: ${NAS_PASS:}
  buffer-dir: ${BUFFER_DIR:./upload_buffer}
  retry:
    initial-delay-ms: 30000
    max-delay-ms: 900000  # 15 minutes max
    multiplier: 2

# JWT Configuration
homevault:
  security:
    jwt-secret: ${JWT_SECRET:base64-encoded-key}  # min 256 bits
    jwt-expiration-ms: 86400000  # 24 hours

# Default admin (only used on first startup if no admin exists)
app:
  admin:
    username: ${APP_ADMIN_USERNAME:admin}
    password: ${APP_ADMIN_PASSWORD:admin}
```

### Environment Variables

| Variable | Description | Default |
|----------|-------------|---------|
| `APP_ADMIN_USERNAME` | Default admin username (first-start only) | `admin` |
| `APP_ADMIN_PASSWORD` | Default admin password (first-start only) | `admin` |
| `NAS_HOST` | NAS hostname or IP | `192.168.1.100` |
| `NAS_SHARE` | SMB share name | `files` |
| `NAS_USER` | SMB username | _(empty)_ |
| `NAS_PASS` | SMB password | _(empty)_ |
| `NAS_PATH` | Path inside the share | `/` |
| `BUFFER_DIR` | Local upload buffer directory | `./upload_buffer` |
| `JWT_SECRET` | Base64-encoded HMAC-SHA256 key (≥256 bits) | dev key |
| `SPRING_PROFILES_ACTIVE` | Active profile (`local` or `internet`) | — |
| `DB_HOST` | PostgreSQL host (`internet` profile) | — |
| `DB_PORT` | PostgreSQL port | — |
| `DB_USER` | PostgreSQL user | — |
| `DB_PASS` | PostgreSQL password | — |

---

## File Status Lifecycle

```
POST /upload
  → PENDING (buffered locally, SHA-256 computed)
  → async transfer →
      STORED_ON_NAS   (success, checksum verified)
      RETRYING        (transfer failed, exponential backoff)
      NAS_UNAVAILABLE (NAS unreachable, retrying)
```

| Status | Description |
|--------|-------------|
| `PENDING` | Buffered locally, awaiting first transfer |
| `STORED_ON_NAS` | Successfully stored and verified on NAS |
| `RETRYING` | Transfer failed, scheduled for retry |
| `NAS_UNAVAILABLE` | NAS unreachable, retrying when available |
| `FAILED` | Critical error (e.g., NAS disk full) |

Retry schedule: starts at 30 s, doubles each attempt, capped at 15 min.  
On application restart, any `PENDING` or `RETRYING` files are automatically re-queued.

---

## Logging

Logging is configured via `src/main/resources/logback-spring.xml`.

### Log Files

| File | Description |
|------|-------------|
| `Logs/log-current.log` | Active log for the current day |
| `Logs/log-<yyyy-MM-dd>.log` | Rotated daily logs |

Files rotate at midnight; **30 days** retained, **1 GB** total cap.

### Log Levels by Profile

| Profile | Root level | `com.homevault` |
|---------|-----------|-----------------|
| `local` | INFO | DEBUG (+ Hibernate SQL) |
| `internet` | WARN | INFO |

---

## Build & Deploy

### Build JAR

```bash
mvn clean package -DskipTests
java -jar target/homevault-0.0.1-SNAPSHOT.jar --spring.profiles.active=internet
```

### Docker (local dev)

```bash
docker-compose -f docker-compose-local.yml up -d
```

### Docker (production)

Configure the required environment variables before starting. The easiest way is a `.env` file in the project root:

```env
NAS_HOST=192.168.1.100
NAS_SHARE=files
NAS_USER=youruser
NAS_PASS=yourpassword
DB_HOST=postgres
DB_PORT=5432
DB_USER=homevault
DB_PASS=homevault_secret
JWT_SECRET=<base64-encoded-256-bit-key>
APP_ADMIN_USERNAME=admin
APP_ADMIN_PASSWORD=changeme
```

Then start the stack:

```bash
docker-compose up -d
```

The API is available at `http://localhost:8080`. SSL is disabled in this mode — terminate TLS at your reverse proxy.

### Minimal Dockerfile

```dockerfile
FROM eclipse-temurin:17-jre-alpine
COPY target/homevault-*.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
```

---

## Architecture

```
Client
  │
  ├─ POST /api/auth/login        →  AuthController  →  JWT token
  │
  ├─ POST /api/admin/users       →  UserController  →  UserService  →  DB (users)
  │
  ├─ POST /api/upload            →  FileUploadController
  │                                   └─ BufferStorageService (disk + DB, owner tagged)
  │                                   └─ AsyncTransferService  ──────────────────────┐
  │                                                                                   ▼
  ├─ GET  /api/files             →  FileController   →  DB (filtered by owner)   NAS (SMB)
  │
  └─ GET  /api/profile           →  ProfileController  →  UserService  →  DB (users)

RetryScheduler: exponential backoff re-queue for PENDING / RETRYING files
StartupRecovery: re-queues stuck files after crash/restart
AdminUserInitializer: creates default admin on first startup
```

---

## License

MIT
