-- ArenaCode Backend - Submission Received Event
-- Evento SUBMISSION_RECEIVED, para o placar mostrar que um jogador aguarda avaliacao (RF12.3, issue #41).

ALTER TABLE match_events DROP CONSTRAINT match_events_type_check;

ALTER TABLE match_events ADD CONSTRAINT match_events_type_check CHECK (type IN (
    'PLAYER_JOINED', 'PLAYER_READY', 'MATCH_STARTED',
    'SUBMISSION_RECEIVED', 'SUBMISSION_EVALUATED', 'MATCH_FINISHED', 'MATCH_EXPIRED'
));
