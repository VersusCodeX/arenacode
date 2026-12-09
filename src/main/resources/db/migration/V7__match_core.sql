-- ArenaCode Backend - Match Core
-- Cria tabelas matches e match_players (RF03) e garante no banco que um jogador participa de
-- no maximo uma partida em andamento (status nao terminal).

CREATE TABLE matches (
    id                  UUID PRIMARY KEY,
    problem_id          UUID NOT NULL REFERENCES problems(id),
    visibility          VARCHAR(20) NOT NULL,
    status              VARCHAR(30) NOT NULL,
    duration_seconds    INTEGER NOT NULL,
    created_by          UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at          TIMESTAMPTZ NULL,
    finished_at         TIMESTAMPTZ NULL,
    version             BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT matches_visibility_check CHECK (visibility IN ('PUBLIC', 'PRIVATE', 'UNLISTED')),
    CONSTRAINT matches_status_check CHECK (status IN (
        'WAITING_FOR_PLAYERS', 'READY', 'ACTIVE', 'FINISHING', 'FINISHED', 'CANCELLED', 'EXPIRED')),
    -- Duracao entre 1 minuto e 3 horas (padrao de 30 minutos definido pela aplicacao)
    CONSTRAINT matches_duration_check CHECK (duration_seconds BETWEEN 60 AND 10800),
    -- Partida iniciada tem started_at
    CONSTRAINT matches_started_at_check CHECK (
        status NOT IN ('ACTIVE', 'FINISHING', 'FINISHED') OR started_at IS NOT NULL),
    -- EXPIRED e reservado a sala que nao chegou a iniciar (requirements.md, RF03)
    CONSTRAINT matches_expired_not_started_check CHECK (
        status <> 'EXPIRED' OR started_at IS NULL),
    -- finished_at preenchido se, e somente se, o status for terminal
    CONSTRAINT matches_finished_at_check CHECK (
        (status IN ('FINISHED', 'CANCELLED', 'EXPIRED')) = (finished_at IS NOT NULL))
);

CREATE INDEX matches_problem_id_idx ON matches (problem_id);
CREATE INDEX matches_created_by_idx ON matches (created_by);

CREATE TRIGGER matches_set_updated_at
    BEFORE UPDATE ON matches
    FOR EACH ROW
    EXECUTE FUNCTION fn_set_updated_at();

CREATE TABLE match_players (
    match_id        UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id),
    side            VARCHAR(20) NOT NULL,
    rating_before   INTEGER NULL,
    rating_after    INTEGER NULL,
    result          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    joined_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- Copia de "partida nao terminal", mantida pelos triggers abaixo; nao e mapeada pela aplicacao
    in_progress     BOOLEAN NOT NULL DEFAULT TRUE,

    PRIMARY KEY (match_id, user_id),
    -- Lados distintos; com dois lados possiveis, no maximo dois jogadores por partida
    CONSTRAINT match_players_match_side_unique UNIQUE (match_id, side),
    CONSTRAINT match_players_side_check CHECK (side IN ('PLAYER_ONE', 'PLAYER_TWO')),
    CONSTRAINT match_players_result_check CHECK (result IN (
        'PENDING', 'WIN', 'LOSS', 'DRAW', 'FORFEIT', 'DISCONNECTED')),
    CONSTRAINT match_players_rating_before_check CHECK (rating_before IS NULL OR rating_before >= 0),
    CONSTRAINT match_players_rating_after_check CHECK (rating_after IS NULL OR rating_after >= 0)
);

-- Historico de partidas por usuario (C4, "Relacionamentos e consultas exigidas")
CREATE INDEX match_players_user_match_idx ON match_players (user_id, match_id);

-- Um jogador participa de no maximo uma partida em andamento
CREATE UNIQUE INDEX match_players_one_in_progress_per_user_idx
    ON match_players (user_id)
    WHERE in_progress;

-- Ao inserir um jogador, copia o estado da partida
CREATE FUNCTION fn_match_players_init_in_progress()
RETURNS TRIGGER AS $$
BEGIN
    SELECT m.status NOT IN ('FINISHED', 'CANCELLED', 'EXPIRED')
      INTO NEW.in_progress
      FROM matches m
     WHERE m.id = NEW.match_id;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER match_players_init_in_progress
    BEFORE INSERT ON match_players
    FOR EACH ROW
    EXECUTE FUNCTION fn_match_players_init_in_progress();

-- Ao mudar o status da partida, atualiza os jogadores
CREATE FUNCTION fn_matches_sync_players_in_progress()
RETURNS TRIGGER AS $$
BEGIN
    UPDATE match_players
       SET in_progress = NEW.status NOT IN ('FINISHED', 'CANCELLED', 'EXPIRED')
     WHERE match_id = NEW.id;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER matches_sync_players_in_progress
    AFTER UPDATE OF status ON matches
    FOR EACH ROW
    WHEN (OLD.status IS DISTINCT FROM NEW.status)
    EXECUTE FUNCTION fn_matches_sync_players_in_progress();
