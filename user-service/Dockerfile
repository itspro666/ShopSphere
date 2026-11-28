# ============================================================
# ShopSphere - Dedicated User Service Dockerfile
# Java 21 | Spring Boot 3
# ============================================================

FROM eclipse-temurin:21-jre

# JVM configuration
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx512m -XX:+UseSerialGC -Dfile.encoding=UTF-8"

# Application directory
WORKDIR /app

# Copy the freshly packaged User Service executable JAR
COPY --chown=10001:10001 target/user-service-2.0.0.jar /app/app.jar

# Run as a non-root user
USER 10001:10001

# User Service port
EXPOSE 8081

# Start the application
ENTRYPOINT ["java", "-jar", "/app/app.jar"]