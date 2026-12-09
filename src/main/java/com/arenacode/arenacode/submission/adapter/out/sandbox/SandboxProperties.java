package com.arenacode.arenacode.submission.adapter.out.sandbox;

import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Configuração do sandbox ({@code app.sandbox.*}, issue #39). Lida somente pelo worker.
 *
 * @param dockerCommand executável do CLI do Docker
 * @param cpus CPUs de cada container
 * @param pidsLimit máximo de processos e threads de cada container
 * @param workspaceSize tamanho do {@code tmpfs} gravável em {@code /sandbox}
 * @param compileTimeout tempo máximo da compilação
 * @param compileMemory memória do container de compilação
 * @param maxProgramSize tamanho máximo do programa compilado
 * @param maxOutputSize saída máxima do programa por caso; acima disso, {@code
 *     OUTPUT_LIMIT_EXCEEDED}. Não pode ser menor que a maior saída esperada (1 MiB)
 * @param maxDiagnosticsSize tamanho máximo do {@code stderr} lido (diagnóstico do compilador e erro
 *     do programa)
 * @param containerOverhead folga além do tempo-limite antes de o worker derrubar o container por
 *     fora (inicialização do container, transferência de arquivos)
 * @param languages imagem pré-aprovada e ajustes de cada linguagem habilitada
 */
@ConfigurationProperties(prefix = "app.sandbox")
public record SandboxProperties(
    @DefaultValue("docker") String dockerCommand,
    @DefaultValue("1") double cpus,
    @DefaultValue("128") int pidsLimit,
    @DefaultValue("64MB") DataSize workspaceSize,
    @DefaultValue("15s") Duration compileTimeout,
    @DefaultValue("512MB") DataSize compileMemory,
    @DefaultValue("16MB") DataSize maxProgramSize,
    @DefaultValue("1MB") DataSize maxOutputSize,
    @DefaultValue("64KB") DataSize maxDiagnosticsSize,
    @DefaultValue("10s") Duration containerOverhead,
    Map<ProgrammingLanguage, LanguageRuntime> languages) {

  public SandboxProperties {
    languages = languages == null ? Map.of() : Map.copyOf(languages);
  }

  /**
   * @param image imagem pré-aprovada; o worker nunca usa outra
   * @param sourceFile nome do arquivo de código-fonte esperado pela imagem
   * @param startupAllowance folga somada ao tempo-limite do problema para a inicialização do
   *     runtime (JVM)
   * @param memoryOverhead memória somada ao limite do problema para o próprio runtime
   */
  public record LanguageRuntime(
      String image,
      String sourceFile,
      @DefaultValue("1s") Duration startupAllowance,
      @DefaultValue("256MB") DataSize memoryOverhead) {}
}
