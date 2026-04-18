@echo off
REM HomeVault Test Script
REM This script builds, tests, and runs the application in Docker

echo ========================================
echo HomeVault Build and Test Script
echo ========================================
echo.

REM Step 1: Check prerequisites
echo [1/6] Checking prerequisites...
docker --version >nul 2>&1
if %errorlevel% neq 0 (
    echo ERROR: Docker is not installed or not in PATH
    pause
    exit /b 1
)
echo Docker: OK
echo.

REM Step 2: Build Docker image
echo [2/6] Building Docker image...
docker build -t homevault:latest .
if %errorlevel% neq 0 (
    echo ERROR: Docker build failed
    pause
    exit /b 1
)
echo Build: OK
echo.

REM Step 3: Run with local profile (H2)
echo [3/6] Starting HomeVault with local profile...
docker-compose -f docker-compose-local.yml up -d
if %errorlevel% neq 0 (
    echo ERROR: Failed to start Docker container
    pause
    exit /b 1
)
echo Container: STARTED
echo.

REM Step 4: Wait for application to start
echo [4/6] Waiting for application to start (max 60 seconds)...
set /a counter=0
:waitloop
timeout /t 3 /nobreak >nul
set /a counter+=3

docker inspect --format='{{.State.Health.Status}}' homevault-local 2>nul | findstr "healthy" >nul
if %errorlevel% equ 0 (
    echo Application: HEALTHY
    goto :healthok
)

if %counter% geq 60 (
    echo ERROR: Application failed to start within 60 seconds
    docker logs homevault-local
    pause
    exit /b 1
)

echo   Waiting... (%counter%s)
goto :waitloop

:healthok
echo.

REM Step 5: Run API tests
echo [5/6] Running API tests...
echo.

echo Test 1: Health endpoint
curl -s http://localhost:8080/health | findstr "UP" >nul
if %errorlevel% equ 0 (
    echo   [PASS] Health endpoint
) else (
    echo   [FAIL] Health endpoint
)

echo Test 2: NAS Health endpoint
curl -s http://localhost:8080/health/nas
echo.

echo Test 3: Login endpoint
curl -s -X POST http://localhost:8080/api/auth/login ^
  -H "Content-Type: application/json" ^
  -d "{\"username\":\"admin\",\"password\":\"admin\"}"
echo.

echo.
echo [6/6] Test Summary
echo ========================================
echo Application is running at: http://localhost:8080
echo Health: http://localhost:8080/health
echo H2 Console: http://localhost:8080/h2-console
echo.
echo To stop the application:
echo   docker-compose -f docker-compose-local.yml down
echo.
echo To view logs:
echo   docker logs -f homevault-local
echo.

pause
