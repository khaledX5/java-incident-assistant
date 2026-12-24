# syntax=docker/dockerfile:1

FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src/main src/main
# Tests and the format check run in CI, not here.
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw --batch-mode --no-transfer-progress -Dmaven.test.skip=true -Dspotless.check.skip=true package \
    && java -Djarmode=tools -jar target/java-incident-assistant-*.jar extract \
        --layers --destination extracted --application-filename application.jar

FROM eclipse-temurin:21-jre
# Holds the embedding model. A volume mounted here takes over the owner of the folder.
ENV EMBEDDING_CACHE_DIR=/var/cache/incident-assistant \
    DJL_CACHE_DIR=/var/cache/incident-assistant/djl
RUN useradd --system --no-create-home app \
    && install --directory --owner=app "$EMBEDDING_CACHE_DIR"
WORKDIR /application
# What changes least comes first, so a new version of the service only replaces the last layer.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "application.jar"]
