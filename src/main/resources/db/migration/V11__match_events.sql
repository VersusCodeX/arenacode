-- ArenaCode Backend - Match Events
-- Eventos da partida entregues por WebSocket, com sequencia monotonica por partida (RF08, issue #37).

-- Sequencia do ultimo evento da partida. Incrementada na mesma transacao da mudanca de estado,
-- sob a trava da linha (FOR UPDATE) ou a versao otimista da partida, entao nao se repete.
ALTER TABLE matches ADD COLUMN last_event_sequence BIGINT NOT NULL DEFAULT 0;

ALTER TABLE matches ADD CONSTRAINT matches_last_event_sequence_check
    CHECK (last_event_sequence >= 0);

CREATE TABLE match_events (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id        UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    sequence_number BIGINT NOT NULL,
    type            VARCHAR(40) NOT NULL,
    -- Jogador que causou o evento; nulo quando foi o sistema (inicio, fim, expiracao).
    actor_user_id   UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    -- Conteudo do evento. Nunca contem codigo-fonte nem dados de casos de teste.
    payload         JSONB NOT NULL,
    occurred_at     TIMESTAMPTZ NOT NULL,

    CONSTRAINT match_events_match_sequence_unique UNIQUE (match_id, sequence_number),
    CONSTRAINT match_events_sequence_check CHECK (sequence_number >= 1),
    CONSTRAINT match_events_type_check CHECK (type IN (
        'PLAYER_JOINED', 'PLAYER_READY', 'MATCH_STARTED',
        'SUBMISSION_EVALUATED', 'MATCH_FINISHED', 'MATCH_EXPIRED'
    )),
    CONSTRAINT match_events_payload_object_check CHECK (jsonb_typeof(payload) = 'object')
);

-- Eventos sao historico: so entram ou saem junto com a partida, nunca mudam.
CREATE OR REPLACE FUNCTION fn_match_events_immutable()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'match events are immutable'
        USING ERRCODE = 'check_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER match_events_immutable
    BEFORE UPDATE ON match_events
    FOR EACH ROW
    EXECUTE FUNCTION fn_match_events_immutable();
