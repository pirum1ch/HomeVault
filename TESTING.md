# HomeVault - Testing and Deployment Guide

## Prerequisites

- **Java 17+** - Verify: `java -version`
- **Maven 3.6+** - Verify: `mvn -version`
- **Docker** - Verify: `docker --version`

## Option 1: Build and Test with Maven (No Docker Required)

### Step 1: Compile the Project

```bash
cd C:\Develop\HomeValt\HomeVault
mvn clean compile
```

### Step 2: Run Unit and Integration Tests

```bash
mvn test
```

This will run:
- `BufferStorageServiceTest` - Unit tests for buffer storage
- `JwtUtilTest` - Unit tests for JWT token generation/validation
- `AuthControllerIntegrationTest` - API tests for authentication
- `FileControllerIntegrationTest` - API tests for file operations
- `HealthControllerIntegrationTest` - API tests for health endpoints
- `SecurityIntegrationTest` - Security configuration tests

### Step 3: Run the Application

```bash
mvn spring-boot:run -Dspring.profiles.active=local
```

Application will start on `http://localhost:8080`

### Step 4: Test API Endpoints

#### Health Check
```bash
curl http://localhost:8080/health
# Expected: {"status":"UP"}
```

#### NAS Health
```bash
curl http://localhost:8080/health/nas
# Expected: {"status":"DOWN"} (NAS not configured in local mode)
```

#### Login
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin"}'
# Expected: {"token":"eyJhbGci..."}
```

#### Upload File
```bash
# First, get token from login
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin"}' | jq -r '.token')

# Upload a file
curl -X POST http://localhost:8080/api/upload \
  -H "Authorization: Bearer $TOKEN" \
  -F "file=@test.txt"
# Expected: 202 Accepted
```

#### List Files
```bash
curl http://localhost:8080/api/files \
  -H "Authorization: Bearer $TOKEN"
# Expected: Array of file metadata
```

## Option 2: Build and Run with Docker

### Step 1: Start Docker Desktop

Make sure Docker Desktop is running. You should see the Docker icon in your system tray.

### Step 2: Build Docker Image

```bash
cd C:\Develop\HomeValt\HomeVault
docker build -t homevault:latest .
```

### Step 3: Run with Local Profile (H2 Database)

```bash
docker-compose -f docker-compose-local.yml up -d
```

This will:
- Build the application image
- Start the container
- Create volumes for upload_buffer and h2_data
- Expose port 8080

### Step 4: Wait for Application to Start

```bash
# Check container status
docker ps

# View logs
docker logs -f homevault-local

# Wait for this message in logs: "Started HomeVaultApplication"
```

### Step 5: Test Application

Run the same curl commands from Option 1, or open in browser:
- Health: http://localhost:8080/health
- H2 Console: http://localhost:8080/h2-console

### Step 6: Stop Application

```bash
docker-compose -f docker-compose-local.yml down
```

## Option 3: Production Deployment with PostgreSQL

### Step 1: Start Full Stack

```bash
docker-compose up -d
```

This will:
- Start PostgreSQL container
- Start HomeVault application with internet profile
- Configure PostgreSQL connection

### Step 2: Verify Deployment

```bash
# Check both containers are running
docker ps

# Check application logs
docker logs -f homevault-app

# Test health endpoint
curl http://localhost:8080/health
```

### Step 3: Stop Stack

```bash
docker-compose down
```

To also remove data volumes:
```bash
docker-compose down -v
```

## Troubleshooting

### Issue: Maven not found

**Solution:** Install Maven or use IntelliJ IDEA's bundled Maven:
- In IntelliJ: `Build` → `Build Project`

### Issue: Port 8080 already in use

**Solution:** Change port in application.yml or use different port:
```bash
mvn spring-boot:run -Dserver.port=9090
```

Or with Docker:
```bash
docker-compose -f docker-compose-local.yml up -d
# Edit docker-compose-local.yml to change port mapping: "9090:8080"
```

### Issue: Docker build fails

**Solution:** Check:
1. Docker Desktop is running
2. No firewall blocking Docker
3. Sufficient disk space
4. Dockerfile syntax is correct

### Issue: Application won't start

**Check logs:**
```bash
# With Maven
# Logs are in console

# With Docker
docker logs homevault-local
```

**Common errors:**
- `NoSuchBeanDefinitionException` - Missing @Component or @Service annotation
- `BindException` - Port already in use
- `SQLException` - Database connection issue
- `IOException` - Cannot create buffer directory

### Issue: Tests fail

**Run specific test:**
```bash
mvn test -Dtest=BufferStorageServiceTest
```

**Skip tests during build:**
```bash
mvn clean package -DskipTests
```

## Running Individual Test Classes

```bash
# Unit tests only
mvn test -Dtest=*Test

# Integration tests only
mvn test -Dtest=*IntegrationTest

# Specific test class
mvn test -Dtest=JwtUtilTest
mvn test -Dtest=AuthControllerIntegrationTest
mvn test -Dtest=FileControllerIntegrationTest
```

## Viewing Test Results

Test results are saved to:
```
target/surefire-reports/
```

HTML reports (if configured):
```
target/site/surefire-report.html
```

## API Testing with Postman

Import this collection to test all endpoints:

1. **Health Check**
   - GET `http://localhost:8080/health`

2. **Login**
   - POST `http://localhost:8080/api/auth/login`
   - Body: `{"username":"admin","password":"admin"}`
   - Save the token from response

3. **Upload File**
   - POST `http://localhost:8080/api/upload`
   - Headers: `Authorization: Bearer {token}`
   - Body: form-data, key=`file`, value=select file

4. **List Files**
   - GET `http://localhost:8080/api/files`
   - Headers: `Authorization: Bearer {token}`

5. **Get File Details**
   - GET `http://localhost:8080/api/files/{id}`
   - Headers: `Authorization: Bearer {token}`

6. **Preview File**
   - GET `http://localhost:8080/api/files/{id}/preview`
   - Headers: `Authorization: Bearer {token}`

## Environment Variables

| Variable | Description | Default | Required |
|----------|-------------|---------|----------|
| `SPRING_PROFILES_ACTIVE` | Spring profile (local/internet) | local | No |
| `BUFFER_DIR` | Buffer directory path | ./upload_buffer | No |
| `JWT_SECRET` | Base64-encoded JWT secret (min 256 bits) | (dev key) | Yes (prod) |
| `APP_ADMIN_USERNAME` | Admin username | admin | No |
| `APP_ADMIN_PASSWORD` | Admin password | admin | No |
| `NAS_HOST` | NAS hostname | 192.168.1.100 | No |
| `NAS_SHARE` | SMB share name | files | No |
| `NAS_USER` | SMB username | (empty) | No |
| `NAS_PASS` | SMB password | (empty) | No |

## Next Steps

1. ✅ Backend implementation complete
2. ✅ Unit tests created
3. ✅ Integration tests created
4. ✅ Docker configuration created
5. ⏳ Run tests and verify
6. ⏳ Deploy to Docker
7. ⏳ Create frontend (React + TypeScript)
