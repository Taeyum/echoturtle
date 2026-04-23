# =====================================================
# Echo Turtle Monolithic App — Dockerfile
# - multi-stage build (build → runtime)
# - JRE 21 (eclipse-temurin) + 비루트 유저 실행
# =====================================================

# ----- Stage 1: Build -----
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace

# Gradle wrapper와 의존성 캐시 분리
COPY gradlew settings.gradle build.gradle ./
COPY gradle/ gradle/
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon || true

# 소스 복사 후 빌드
COPY src/ src/
RUN ./gradlew bootJar --no-daemon -x test

# ----- Stage 2: Runtime -----
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# wget (헬스체크용)
RUN apk add --no-cache wget tzdata && \
    cp /usr/share/zoneinfo/UTC /etc/localtime && \
    echo "UTC" > /etc/timezone && \
    addgroup -g 1000 spring && \
    adduser -u 1000 -G spring -D spring

COPY --from=builder /workspace/build/libs/*.jar app.jar
RUN chown spring:spring app.jar

USER spring

EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
