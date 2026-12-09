-- ArenaCode Backend - Submissions
-- Submissoes de codigo e resultado da execucao (RF04, issue #38). Na Fase 1 a tabela de submissoes
-- e a propria fila do worker (ADR 0006): a API grava QUEUED e o worker reivindica com
-- FOR UPDATE SKIP LOCKED.

CREATE TABLE submissions (
    id                  UUID PRIMARY KEY,
    match_id            UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    user_id             UUID NOT NULL REFERENCES users(id),
    problem_id          UUID NOT NULL REFERENCES problems(id),
    language            VARCHAR(30) NOT NULL,
    source_code         TEXT NOT NULL,
    idempotency_key     VARCHAR(100) NULL,
    status              VARCHAR(30) NOT NULL,
    submitted_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- Reivindicacao pelo worker e tentativas (ADR 0006, recuperacao)
    claimed_at          TIMESTAMPTZ NULL,
    execution_attempts  INTEGER NOT NULL DEFAULT 0,
    evaluated_at        TIMESTAMPTZ NULL,

    CONSTRAINT submissions_language_check CHECK (language IN (
        'JAVA_21', 'PYTHON_3', 'JAVASCRIPT_NODE', 'C_17')),
    CONSTRAINT submissions_status_check CHECK (status IN (
        'QUEUED', 'RUNNING', 'ACCEPTED', 'WRONG_ANSWER', 'COMPILATION_ERROR', 'RUNTIME_ERROR',
        'TIME_LIMIT_EXCEEDED', 'MEMORY_LIMIT_EXCEEDED', 'OUTPUT_LIMIT_EXCEEDED', 'SYSTEM_ERROR',
        'CANCELLED')),
    -- Teto fisico; o limite efetivo e da aplicacao (app.submission.max-source-size)
    CONSTRAINT submissions_source_code_size_check CHECK (
        octet_length(source_code) BETWEEN 1 AND 1048576),
    CONSTRAINT submissions_idempotency_key_check CHECK (
        idempotency_key IS NULL OR idempotency_key ~ '^[!-~]{1,100}$'),
    CONSTRAINT submissions_execution_attempts_check CHECK (execution_attempts >= 0),
    -- Em execucao tem reivindicacao
    CONSTRAINT submissions_running_claimed_check CHECK (
        status <> 'RUNNING' OR claimed_at IS NOT NULL),
    -- evaluated_at preenchido se, e somente se, o status for terminal
    CONSTRAINT submissions_evaluated_at_check CHECK (
        (status IN ('QUEUED', 'RUNNING')) = (evaluated_at IS NULL))
);

-- Indice composto do C4 (consultas por problema, linguagem e estado)
CREATE INDEX submissions_problem_language_status_idx
    ON submissions (problem_id, language, status, submitted_at DESC);

-- Fila do worker: so as submissoes aguardando, em ordem de chegada
CREATE INDEX submissions_queue_idx ON submissions (submitted_at) WHERE status = 'QUEUED';

-- Placar da partida e intervalo minimo entre envios do mesmo jogador
CREATE INDEX submissions_match_user_submitted_idx ON submissions (match_id, user_id, submitted_at);

-- Idempotencia (RF04.7): a mesma chave do mesmo usuario identifica uma unica submissao
CREATE UNIQUE INDEX submissions_user_idempotency_key_idx
    ON submissions (user_id, idempotency_key) WHERE idempotency_key IS NOT NULL;

-- Estado terminal e imutavel (RF04). Garantido no banco porque o worker grava por SQL direto.
CREATE OR REPLACE FUNCTION fn_submissions_terminal_status_immutable()
RETURNS TRIGGER AS $$
BEGIN
    IF OLD.status NOT IN ('QUEUED', 'RUNNING') AND NEW.status IS DISTINCT FROM OLD.status THEN
        RAISE EXCEPTION 'submission % is in terminal status % and cannot change',
            OLD.id, OLD.status
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER submissions_terminal_status_immutable
    BEFORE UPDATE OF status ON submissions
    FOR EACH ROW
    EXECUTE FUNCTION fn_submissions_terminal_status_immutable();

CREATE TABLE execution_results (
    id              UUID PRIMARY KEY,
    submission_id   UUID NOT NULL REFERENCES submissions(id) ON DELETE CASCADE,
    verdict         VARCHAR(30) NOT NULL,
    tests_total     INTEGER NOT NULL,
    tests_passed    INTEGER NOT NULL,
    execution_ms    INTEGER NULL,
    memory_kb       INTEGER NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- No maximo um resultado por submissao
    CONSTRAINT execution_results_submission_unique UNIQUE (submission_id),
    CONSTRAINT execution_results_verdict_check CHECK (verdict IN (
        'ACCEPTED', 'WRONG_ANSWER', 'COMPILATION_ERROR', 'RUNTIME_ERROR', 'TIME_LIMIT_EXCEEDED',
        'MEMORY_LIMIT_EXCEEDED', 'OUTPUT_LIMIT_EXCEEDED', 'SYSTEM_ERROR')),
    CONSTRAINT execution_results_tests_check CHECK (
        tests_total >= 0 AND tests_passed BETWEEN 0 AND tests_total),
    CONSTRAINT execution_results_accepted_check CHECK (
        verdict <> 'ACCEPTED' OR (tests_total > 0 AND tests_passed = tests_total)),
    CONSTRAINT execution_results_metrics_check CHECK (
        (execution_ms IS NULL OR execution_ms >= 0) AND (memory_kb IS NULL OR memory_kb >= 0))
);
