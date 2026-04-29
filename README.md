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
- **Multi-Protocol NAS**: SMB/CIFS and WebDAV backends, selectable per connection
- **WebDAV Server**: Exposes buffered files as a WebDAV share at `/webdav/**`
- **NAS Connection Management**: CRUD API for NAS connections; hot-swap active connection

## Tech Stack

- **Backend**: Java 17, Spring Boot 3.2.3
- **Database**: H2 (dev) / PostgreSQL (prod)
- **NAS Protocol**: SMB via jcifs-ng; WebDAV via Sardine client
- **WebDAV Server**: Custom Spring MVC controller (PROPFIND/GET/DELETE/OPTIONS at `/webdav/**`)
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

### NAS Connections (ADMIN only)

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/nas/connections` | List all NAS connections |
| GET | `/api/nas/connections/{id}` | Get a single connection |
| POST | `/api/nas/connections` | Create a new NAS connection |
| PUT | `/api/nas/connections/{id}` | Update a connection |
| DELETE | `/api/nas/connections/{id}` | Delete a connection |
| POST | `/api/nas/connections/{id}/activate` | Set as the active NAS connection |
| GET | `/api/nas/connections/{id}/test` | Test reachability of a connection |

**Create SMB connection — request:**
```json
{
  "name": "Home NAS",
  "host": "192.168.1.100",
  "share": "files",
  "username": "nasuser",
  "password": "secret",
  "path": "/uploads",
  "type": "SMB",
  "port": null
}
```

**Create WebDAV connection — request:**
```json
{
  "name": "Cloud WebDAV",
  "host": "https://nas.example.com/webdav/",
  "share": null,
  "username": "webdavuser",
  "password": "secret",
  "path": "My Files/uploads",
  "type": "WEBDAV",
  "port": null
}
```

> For WebDAV, `host` is the full base URL (including protocol and base path). `share` is not used and should be `null`.

**Response `201 Created` / `200 OK`:**
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "name": "Cloud WebDAV",
  "host": "https://nas.example.com/webdav/",
  "share": null,
  "username": "webdavuser",
  "path": "My Files/uploads",
  "active": false,
  "type": "WEBDAV",
  "port": null,
  "createdAt": "2026-04-28T10:00:00",
  "updatedAt": "2026-04-28T10:00:00"
}
```

**Test connection — response:**
```json
{"reachable": true}
```

---

### NAS Browse (ADMIN only)

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/nas/browse` | List root directory of the active NAS connection |
| GET | `/api/nas/browse?path=/subdir` | List a sub-directory |

**Response `200 OK`:**
```json
[
  {"name": "documents", "isDirectory": true, "size": null, "lastModified": "2026-04-28T09:00:00"},
  {"name": "photo.jpg", "isDirectory": false, "size": 204800, "lastModified": "2026-04-27T18:30:00"}
]
```

Returns `503 Service Unavailable` when no active connection exists.

---

### WebDAV Server

HomeVault exposes buffered files as a read-accessible WebDAV collection at `/webdav/**`. All requests require JWT authentication.

| Method | Path | Description |
|--------|------|-------------|
| PROPFIND | `/webdav/` | List all buffered files (207 Multi-Status) |
| OPTIONS | `/webdav/` | Return supported WebDAV methods |
| GET | `/webdav/{uuid}_{filename}` | Download a buffered file |
| DELETE | `/webdav/{uuid}_{filename}` | Delete a buffered file |

Files are exposed as `{uuid}_{originalFileName}` (e.g., `550e8400-..._report.pdf`).

**Mount in Windows Explorer:** `http://localhost:8080/webdav/` (add `Authorization: Bearer <token>` header or use a WebDAV client such as Cyberduck/WinSCP that supports token auth).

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
# NAS Configuration
nas:
  # SMB/CIFS backend — seeded on first startup if NAS_HOST is set
  smb:
    host: ${NAS_HOST:}
    share: ${NAS_SHARE:}
    username: ${NAS_USER:}
    password: ${NAS_PASS:}
    path: ${NAS_PATH:/}
  # WebDAV backend — seeded on first startup if WEBDAV_URL is set
  webdav:
    url: ${WEBDAV_URL:}
    username: ${WEBDAV_USER:}
    password: ${WEBDAV_PASS:}
    path: ${WEBDAV_PATH:/}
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
| `NAS_HOST` | SMB NAS hostname or IP (seeds SMB connection on first start) | _(empty)_ |
| `NAS_SHARE` | SMB share name | _(empty)_ |
| `NAS_USER` | SMB username | _(empty)_ |
| `NAS_PASS` | SMB password | _(empty)_ |
| `NAS_PATH` | Path inside the SMB share | `/` |
| `WEBDAV_URL` | Full WebDAV base URL, e.g. `https://nas.example.com/webdav/` (seeds WebDAV connection on first start) | _(empty)_ |
| `WEBDAV_USER` | WebDAV username | _(empty)_ |
| `WEBDAV_PASS` | WebDAV password | _(empty)_ |
| `WEBDAV_PATH` | Sub-path within the WebDAV server | `/` |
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
# Set either NAS_HOST (SMB) or WEBDAV_URL (WebDAV), or both.
# If both are set, WebDAV is seeded first and activated by default.
NAS_HOST=192.168.1.100
NAS_SHARE=files
NAS_USER=youruser
NAS_PASS=yourpassword

# WEBDAV_URL=https://nas.example.com/webdav/
# WEBDAV_USER=webdavuser
# WEBDAV_PASS=secret
# WEBDAV_PATH=uploads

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
  │                                   └─ AsyncTransferService  ──────────────────────────┐
  │                                                                                       ▼
  ├─ GET  /api/files             →  FileController   →  DB (filtered by owner)   NasConnectionManager
  │                                                                                  │
  ├─ GET  /api/nas/connections   →  NasConnectionController  →  NasConnectionService │
  │                                                              (CRUD + activate)   │
  │                                                                        ┌─────────┤
  ├─ GET  /api/nas/browse        →  NasBrowseController  ─────────────────►│  SMB    │ (jcifs-ng)
  │                                                                        │  WebDAV │ (Sardine)
  ├─ PROPFIND /webdav/           →  HomeVaultWebDavController              └─────────┘
  │           (lists buffered files; GET streams from buffer)
  │
  └─ GET  /api/profile           →  ProfileController  →  UserService  →  DB (users)

RetryScheduler: exponential backoff re-queue for PENDING / RETRYING files
StartupRecovery: re-queues stuck files after crash/restart
AdminUserInitializer: creates default admin on first startup
NasConnectionInitializer: seeds SMB/WebDAV connection from env vars on first startup
```

---

## License

MIT
