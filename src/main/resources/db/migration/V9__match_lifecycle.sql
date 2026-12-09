-- ArenaCode Backend - Match Lifecycle
-- Confirmacao de "pronto" de cada jogador e apoio ao relogio das partidas (RF03, issue #36).

-- Momento em que o jogador confirmou estar pronto; a partida inicia quando os dois confirmam.
ALTER TABLE match_players ADD COLUMN ready_at TIMESTAMPTZ NULL;

ALTER TABLE match_players ADD CONSTRAINT match_players_ready_at_check
    CHECK (ready_at IS NULL OR ready_at >= joined_at);

-- O relogio das partidas busca, a cada poucos segundos, partidas nao terminais por status.
-- Parcial: partidas encerradas, a grande maioria com o tempo, ficam fora do indice.
CREATE INDEX matches_open_status_idx ON matches (status, created_at)
    WHERE status IN ('WAITING_FOR_PLAYERS', 'READY', 'ACTIVE', 'FINISHING');
