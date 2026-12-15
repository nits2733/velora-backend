# Multi-stage build so the final image ships only the built jar, not the
# Maven cache/build tools.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar

# The platform injects PORT at runtime; application.yml reads server.port from ${PORT:8080}.
# Run as a non-root user; size the heap from the container limit and exit on OOM so the platform restarts it.
# (Local-disk uploads, if STORAGE_UPLOAD_DIR is used, need a writable volume for this user.)
RUN useradd --system --no-create-home --uid 10001 velora \
    && mkdir -p /app/uploads && chown -R velora /app
USER velora
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
