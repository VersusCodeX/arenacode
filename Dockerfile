# Imagem da aplicacao ArenaCode (RNF08.1 — build multi-stage).
# Testes, Spotless e SpotBugs rodam no CI; este build apenas empacota o jar.

# ---------- Stage 1: build com JDK completo ----------
FROM eclipse-temurin:21-jdk AS builder
WORKDIR /workspace

# Wrapper e scripts de build primeiro, para reaproveitar o cache de dependencias.
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
RUN chmod +x gradlew \
    && ./gradlew dependencies --no-daemon > /dev/null

COPY src ./src
RUN ./gradlew bootJar --no-daemon

# Extrai o jar em camadas do Spring Boot (dependencias mudam menos que o codigo).
RUN cp build/libs/*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# ---------- Stage 2: runtime com JRE minimo ----------
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Atualiza pacotes do Alpine (a imagem base pode trazer versoes com CVEs ja corrigidos)
# e cria usuario nao-root dedicado.
RUN apk upgrade --no-cache \
    && addgroup -S arenacode && adduser -S -G arenacode -H -s /sbin/nologin arenacode

COPY --from=builder --chown=arenacode:arenacode /workspace/extracted/dependencies/ ./
COPY --from=builder --chown=arenacode:arenacode /workspace/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=arenacode:arenacode /workspace/extracted/snapshot-dependencies/ ./
COPY --from=builder --chown=arenacode:arenacode /workspace/extracted/application/ ./

USER arenacode

ENV SPRING_PROFILES_ACTIVE=prod \
    SERVER_PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0"

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=3 \
    CMD wget -qO- "http://127.0.0.1:${SERVER_PORT}/actuator/health" > /dev/null || exit 1

ENTRYPOINT ["java", "-jar", "application.jar"]
