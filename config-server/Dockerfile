# syntax=docker/dockerfile:1.7
# SmartBill config-server: Spring Cloud Config Server (native backend).
# Build from the repository root (multi-module project):
#   docker build -f config-server/Dockerfile -t smartbill/config-server:local .

# ---- build stage ---------------------------------------------------------------------------------
FROM eclipse-temurin:21.0.13_9-jdk-alpine AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY common-library/ common-library/
COPY discovery-server/ discovery-server/
COPY config-server/ config-server/
COPY api-gateway/ api-gateway/
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q -pl config-server -am package -DskipTests
# Split the fat jar into layers so dependency layers are cached between application rebuilds.
RUN java -Djarmode=tools -jar config-server/target/config-server.jar extract --layers --launcher --destination /workspace/extracted

# ---- runtime stage -------------------------------------------------------------------------------
FROM eclipse-temurin:21.0.13_9-jre-alpine
RUN addgroup -S smartbill && adduser -S -G smartbill -H -s /sbin/nologin smartbill
WORKDIR /app
COPY --from=build --chown=smartbill:smartbill /workspace/extracted/dependencies/ ./
COPY --from=build --chown=smartbill:smartbill /workspace/extracted/spring-boot-loader/ ./
COPY --from=build --chown=smartbill:smartbill /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=smartbill:smartbill /workspace/extracted/application/ ./
USER smartbill
ENV TZ=UTC \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Duser.timezone=UTC -Djava.security.egd=file:/dev/urandom"
EXPOSE 8888
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD wget -qO- http://localhost:8888/actuator/health/liveness >/dev/null 2>&1 || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
