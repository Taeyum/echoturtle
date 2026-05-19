# =====================================================
# EchoTurtle engagement-service — Multi-stage Dockerfile
# 빌드 컨텍스트: backend/msa/
# =====================================================

FROM gradle:8-jdk21-alpine AS builder
WORKDIR /workspace

COPY gradlew gradle.properties settings.gradle.kts build.gradle.kts ./
COPY gradle/ gradle/
COPY libs/ libs/

COPY services/engagement-service/build.gradle.kts services/engagement-service/build.gradle.kts
RUN chmod +x gradlew && \
    ./gradlew :services:engagement-service:dependencies --no-daemon || true

COPY services/engagement-service/src services/engagement-service/src
RUN ./gradlew :services:engagement-service:bootJar --no-daemon -x test \
    && rm -f services/engagement-service/build/libs/*-plain.jar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN apk add --no-cache wget tzdata libc6-compat && \
    cp /usr/share/zoneinfo/Asia/Seoul /etc/localtime && \
    echo "Asia/Seoul" > /etc/timezone && \
    addgroup -g 1000 spring && \
    adduser -u 1000 -G spring -D spring

COPY --from=builder /workspace/services/engagement-service/build/libs/*.jar app.jar
RUN chown spring:spring app.jar

USER spring

EXPOSE 8080

ENV SERVER_PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8080/actuator/health/liveness || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
