# =====================================================
# EchoTurtle chat-media-service — Multi-stage Dockerfile
# 빌드 컨텍스트: backend/msa/
# 의존: PostgreSQL + MongoDB + Kafka + S3/MinIO
# =====================================================

FROM gradle:8-jdk21-alpine AS builder
WORKDIR /workspace

COPY gradlew gradle.properties settings.gradle.kts build.gradle.kts ./
COPY gradle/ gradle/
COPY libs/ libs/

COPY services/chat-media-service/build.gradle.kts services/chat-media-service/build.gradle.kts
RUN chmod +x gradlew && \
    ./gradlew :services:chat-media-service:dependencies --no-daemon || true

COPY services/chat-media-service/src services/chat-media-service/src
RUN ./gradlew :services:chat-media-service:bootJar --no-daemon -x test \
    && rm -f services/chat-media-service/build/libs/*-plain.jar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN apk add --no-cache wget tzdata libc6-compat && \
    cp /usr/share/zoneinfo/Asia/Seoul /etc/localtime && \
    echo "Asia/Seoul" > /etc/timezone && \
    addgroup -g 1000 spring && \
    adduser -u 1000 -G spring -D spring

COPY --from=builder /workspace/services/chat-media-service/build/libs/*.jar app.jar
RUN chown spring:spring app.jar

USER spring

EXPOSE 8080

ENV SERVER_PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8080/actuator/health/liveness || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
