@REM Maven Wrapper for Windows
@REM This script downloads and runs Maven for the project

@echo off
setlocal

set MAVEN_VERSION=3.9.6
set WRAPPER_DIR=%~dp0.mvn\wrapper
set MAVEN_HOME=%WRAPPER_DIR%\maven

if not exist "%MAVEN_HOME%\bin\mvn.cmd" (
    echo Installing Maven %MAVEN_VERSION%...
    
    if not exist "%WRAPPER_DIR%" mkdir "%WRAPPER_DIR%"
    
    set MAVEN_URL=https://archive.apache.org/dist/maven/maven-3/%MAVEN_VERSION%/binaries/apache-maven-%MAVEN_VERSION%-bin.zip
    set MAVEN_ZIP=%WRAPPER_DIR%\maven.zip
    
    echo Downloading from %MAVEN_URL%
    powershell -Command "Invoke-WebRequest -Uri '%MAVEN_URL%' -OutFile '%MAVEN_ZIP%'"
    
    echo Extracting...
    powershell -Command "Expand-Archive -Path '%MAVEN_ZIP%' -DestinationPath '%WRAPPER_DIR%' -Force"
    
    move "%WRAPPER_DIR%\apache-maven-%MAVEN_VERSION%" "%MAVEN_HOME%"
    del "%MAVEN_ZIP%"
    
    echo Maven installed to %MAVEN_HOME%
)

call "%MAVEN_HOME%\bin\mvn.cmd" %*
