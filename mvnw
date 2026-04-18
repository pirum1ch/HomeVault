#!/bin/sh
# Maven Wrapper script - downloads Maven if not present

MAVEN_VERSION=3.9.6
WRAPPER_DIR="$(cd "$(dirname "$0")" && pwd)/.mvn/wrapper"
MAVEN_HOME="$WRAPPER_DIR/maven"

if [ ! -f "$MAVEN_HOME/bin/mvn" ]; then
    echo "Installing Maven $MAVEN_VERSION..."
    mkdir -p "$WRAPPER_DIR"
    
    curl -L "https://archive.apache.org/dist/maven/maven-3/$MAVEN_VERSION/binaries/apache-maven-$MAVEN_VERSION-bin.zip" \
         -o "$WRAPPER_DIR/maven.zip"
    
    unzip -q "$WRAPPER_DIR/maven.zip" -d "$WRAPPER_DIR"
    mv "$WRAPPER_DIR/apache-maven-$MAVEN_VERSION" "$MAVEN_HOME"
    rm "$WRAPPER_DIR/maven.zip"
    
    echo "Maven installed to $MAVEN_HOME"
fi

exec "$MAVEN_HOME/bin/mvn" "$@"
