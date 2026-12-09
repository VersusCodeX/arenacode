package com.arenacode.arenacode.submission.adapter.out.sandbox;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class RunReportTest {

  @Test
  void shouldReadTheLastReportLine() {
    String stderr =
        "ARENACODE-RESULT exit=0 time_ms=1 memory_kb=1 timed_out=0 oom=0\n"
            + "Exception in thread \"main\"\n"
            + "\nARENACODE-RESULT exit=1 time_ms=52 memory_kb=27392 timed_out=0 oom=1\n";

    assertThat(RunReport.parse(bytes(stderr))).contains(new RunReport(1, 52, 27392, false, true));
  }

  @Test
  void unmeasuredMemoryShouldBeNull() {
    RunReport report =
        RunReport.parse(
                bytes("ARENACODE-RESULT exit=124 time_ms=2006 memory_kb=-1 timed_out=1 oom=0"))
            .orElseThrow();

    assertThat(report.timedOut()).isTrue();
    assertThat(report.measuredMemoryKb()).isNull();
  }

  @Test
  void missingOrBrokenReportShouldBeEmpty() {
    assertThat(RunReport.parse(bytes("docker: Error response from daemon"))).isEmpty();
    assertThat(RunReport.parse(bytes("ARENACODE-RESULT exit=x time_ms=1"))).isEmpty();
  }

  private static byte[] bytes(String value) {
    return value.getBytes(StandardCharsets.UTF_8);
  }
}
