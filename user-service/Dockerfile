# syntax=docker/dockerfile:1.7
# SmartBill user-service: Staff users, roles and shop access.
# Build from the repository root (multi-module project):
#   docker build -f user-service/Dockerfile -t smartbill/user-service:local .

# ---- build stage ---------------------------------------------------------------------------------
FROM eclipse-temurin:21.0.13_9-jdk-alpine AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q -pl user-service -am package -DskipTests
# Split the fat jar into layers so dependency layers are cached between application rebuilds.
RUN java -Djarmode=tools -jar user-service/target/user-service.jar extract --layers --launcher --destination /workspace/extracted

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
EXPOSE 8083
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD wget -qO- http://localhost:8083/actuator/health/liveness >/dev/null 2>&1 || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
