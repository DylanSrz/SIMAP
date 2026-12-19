-- ============================================================================
-- SIMAP - Script DDL de Referencia para simap-notifications (PostgreSQL 16+)
-- Esquema independiente propiedad exclusiva de apps/simap-notifications:
--   - Misma instancia PostgreSQL (ADR 0002), esquema y migraciones propias
--     desacopladas de simap-core (ADR 0003).
--   - No ejecutar dentro de las migraciones de simap-core.
-- ============================================================================

CREATE SCHEMA IF NOT EXISTS notificaciones;

CREATE TABLE notificaciones.notificacion (
    id                 BIGSERIAL PRIMARY KEY,
    event_id           UUID NOT NULL,
    routing_key        VARCHAR(80) NOT NULL,
    destinatario_email VARCHAR(150) NOT NULL,
    usuario_id_ref     BIGINT NULL,
    asunto             VARCHAR(200) NOT NULL,
    plantilla          VARCHAR(80) NOT NULL,
    payload            JSONB NOT NULL,
    estado             VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE'
                       CHECK (estado IN ('PENDIENTE', 'ENVIADA', 'FALLIDA', 'DLQ')),
    intentos           SMALLINT NOT NULL DEFAULT 0 CHECK (intentos >= 0),
    ultimo_error       TEXT NULL,
    message_id_ses     VARCHAR(120) NULL,
    enviada_en         TIMESTAMPTZ NULL,
    creado_en          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- Un evento puede notificar a múltiples destinatarios (ej. orden.estado_cambiado);
    -- la idempotencia de entrega se garantiza por par (event_id, destinatario_email).
    UNIQUE (event_id, destinatario_email)
);

CREATE INDEX idx_notificacion_estado
    ON notificaciones.notificacion(estado, creado_en DESC);
CREATE INDEX idx_notificacion_event_id
    ON notificaciones.notificacion(event_id);
