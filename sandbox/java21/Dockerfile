# Imagem pre-aprovada de execucao Java 21 do sandbox (ADR 0005, issue #39).
# O worker so usa imagens listadas em app.sandbox.languages; o cliente nunca escolhe imagem nem comando.
# Contrato com o worker (DockerSandboxClient):
#   /opt/judge/compile                                  stdin: tar com Main.java; stdout: programa (jar)
#   /opt/judge/run <timeout_ms> <memory_kb> <stderr_limit>  stdin: tar com program.jar e input
# Cada execucao roda num container descartavel, com rede desligada, rootfs somente leitura e
# /sandbox em tmpfs (opcoes no DockerSandboxClient).
FROM eclipse-temurin:21-jdk

RUN groupadd --gid 10001 sandbox \
    && useradd --uid 10001 --gid 10001 --no-create-home --home-dir /sandbox --shell /usr/sbin/nologin sandbox

COPY compile run /opt/judge/
RUN chmod 0555 /opt/judge/compile /opt/judge/run

USER 10001:10001
WORKDIR /sandbox
