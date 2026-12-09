-- ArenaCode Backend - Match Invitations
-- Convites por link para salas privadas (RF03.3). Somente o hash SHA-256 do token e persistido.

CREATE TABLE match_invitations (
    id          UUID PRIMARY KEY,
    match_id    UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL,
    status      VARCHAR(20) NOT NULL,
    invited_by  UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    accepted_by UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at  TIMESTAMPTZ NOT NULL,
    accepted_at TIMESTAMPTZ NULL,

    CONSTRAINT match_invitations_token_hash_unique UNIQUE (token_hash),
    CONSTRAINT match_invitations_token_hash_format_check CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT match_invitations_status_check CHECK (status IN (
        'PENDING', 'ACCEPTED', 'REVOKED', 'EXPIRED', 'DECLINED')),
    CONSTRAINT match_invitations_expiry_check CHECK (expires_at > created_at),
    CONSTRAINT match_invitations_accepted_at_check CHECK (
        (status = 'ACCEPTED') = (accepted_at IS NOT NULL))
);

CREATE INDEX match_invitations_match_id_idx ON match_invitations (match_id);

-- No maximo um convite pendente por partida
CREATE UNIQUE INDEX match_invitations_one_pending_per_match_idx
    ON match_invitations (match_id)
    WHERE status = 'PENDING';
