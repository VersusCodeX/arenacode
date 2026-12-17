# Imagem da aplicacao ArenaCode (RNF08.1 — build multi-stage).
# Testes, Spotless e SpotBugs rodam no CI; este build apenas empacota o jar.

# ---------- Stage 1: build com JDK completo ----------
FROM eclipse-temurin:21-jdk AS builder
WORKDIR /workspace

# Retry mais tolerante ao baixar dependencias: o Maven Central responde 429 (Too Many Requests)
# a IPs compartilhados, como os runners do GitHub Actions. O Gradle ja trata 429 como erro
# transitorio, mas o padrao (3 tentativas, espera inicial de 1s) desiste rapido demais.
# Aqui: 6 tentativas, espera inicial de 5s dobrando a cada falha. As propriedades precisam ir na
# JVM do build (org.gradle.jvmargs); -D direto na linha de comando nao tem efeito. -Xmx e
# MaxMetaspaceSize repetem os padroes do Gradle, que deixam de valer quando jvmargs e definido.
ARG GRADLE_JVMARGS="-Xmx512m -XX:MaxMetaspaceSize=384m -Dorg.gradle.internal.repository.max.tentatives=6 -Dorg.gradle.internal.repository.initial.backoff=5000"

# Wrapper e scripts de build primeiro, para reaproveitar o cache de dependencias.
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
RUN chmod +x gradlew \
    && ./gradlew dependencies --no-daemon "-Dorg.gradle.jvmargs=${GRADLE_JVMARGS}" > /dev/null

COPY src ./src
RUN ./gradlew bootJar --no-daemon "-Dorg.gradle.jvmargs=${GRADLE_JVMARGS}"

# Extrai o jar em camadas do Spring Boot (dependencias mudam menos que o codigo).
RUN cp build/libs/*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# ---------- Stage 2: base comum da API e do worker (JRE minimo) ----------
FROM eclipse-temurin:21-jre-alpine AS runtime-base
WORKDIR /app

# Atualiza pacotes do Alpine (a imagem base pode trazer versoes com CVEs ja corrigidos)
# e cria usuario nao-root dedicado.
# SECURITY_REFRESH: um valor novo (a CI e o deploy passam a data do dia) faz esta etapa rodar de
# novo em vez de vir do cache, que congelaria as correcoes do Alpine (#69). O build do Gradle,
# no estagio anterior, continua no cache.
ARG SECURITY_REFRESH=
RUN echo "security refresh: ${SECURITY_REFRESH:-none}" \
    && apk upgrade --no-cache \
    && addgroup -S arenacode && adduser -S -G arenacode -H -s /sbin/nologin arenacode

COPY --from=builder --chown=arenacode:arenacode /workspace/extracted/dependencies/ ./
COPY --from=builder --chown=arenacode:arenacode /workspace/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=arenacode:arenacode /workspace/extracted/snapshot-dependencies/ ./
COPY --from=builder --chown=arenacode:arenacode /workspace/extracted/application/ ./

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0"

ENTRYPOINT ["java", "-jar", "application.jar"]

# ---------- Stage 3: worker de execucao (ADR 0006, #40) ----------
# docker build --target worker. O mesmo jar no perfil worker: consome a fila e roda o codigo no
# sandbox pelo Docker do host (socket montado pelo docker-compose.yml). Sem porta HTTP; a saude e
# o arquivo de heartbeat, tocado a cada app.worker.heartbeat-interval (padrao 10s).
FROM runtime-base AS worker

RUN apk add --no-cache docker-cli

USER arenacode

ENV SPRING_PROFILES_ACTIVE=prod,worker

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=3 \
    CMD test $(( $(date +%s) - $(stat -c %Y /tmp/arenacode-worker.alive) )) -lt 60 || exit 1

# ---------- Stage 4: API (alvo padrao) ----------
FROM runtime-base AS runtime

USER arenacode

ENV SPRING_PROFILES_ACTIVE=prod \
    SERVER_PORT=8080

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=3 \
    CMD wget -qO- "http://127.0.0.1:${SERVER_PORT}/actuator/health" > /dev/null || exit 1
