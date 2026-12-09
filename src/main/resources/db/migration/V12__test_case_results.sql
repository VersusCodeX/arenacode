-- ArenaCode Backend - Test Case Results
-- Resultado por caso de teste e saida do compilador, gravados pelo worker de submissao (RF04.4, issue #40).

-- Saida do compilador, truncada pelo sandbox; mostrada so ao autor da submissao.
-- Nao envolve casos de teste: a compilacao acontece antes de qualquer entrada.
ALTER TABLE execution_results ADD COLUMN compiler_output TEXT NULL;

ALTER TABLE execution_results ADD CONSTRAINT execution_results_compiler_output_size_check
    CHECK (compiler_output IS NULL OR octet_length(compiler_output) <= 65536);

-- Resultado de cada caso de teste. Guarda so veredito e metricas: a saida e o stderr do programa
-- podem ecoar a entrada de um caso privado.
CREATE TABLE test_case_results (
    id                  UUID PRIMARY KEY,
    execution_result_id UUID NOT NULL REFERENCES execution_results(id) ON DELETE CASCADE,
    -- Nulo se o caso de teste for apagado depois; o ordinal continua identificando a posicao.
    test_case_id        UUID NULL REFERENCES test_cases(id) ON DELETE SET NULL,
    ordinal             INTEGER NOT NULL,
    verdict             VARCHAR(30) NOT NULL,
    execution_ms        INTEGER NULL,
    memory_kb           INTEGER NULL,

    CONSTRAINT test_case_results_result_ordinal_unique UNIQUE (execution_result_id, ordinal),
    CONSTRAINT test_case_results_ordinal_check CHECK (ordinal >= 1),
    CONSTRAINT test_case_results_verdict_check CHECK (verdict IN (
        'ACCEPTED', 'WRONG_ANSWER', 'RUNTIME_ERROR', 'TIME_LIMIT_EXCEEDED',
        'MEMORY_LIMIT_EXCEEDED', 'OUTPUT_LIMIT_EXCEEDED', 'SYSTEM_ERROR')),
    CONSTRAINT test_case_results_metrics_check CHECK (
        (execution_ms IS NULL OR execution_ms >= 0) AND (memory_kb IS NULL OR memory_kb >= 0))
);

-- Recuperacao do worker: submissoes RUNNING cuja reivindicacao expirou.
CREATE INDEX submissions_running_claimed_idx ON submissions (claimed_at)
    WHERE status = 'RUNNING';
