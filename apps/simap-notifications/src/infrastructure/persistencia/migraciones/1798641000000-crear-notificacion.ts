import { MigrationInterface, QueryRunner } from 'typeorm';

/** DDL de referencia: docs/datos/schema-notifications.sql */
export class CrearNotificacion1798641000000 implements MigrationInterface {
  async up(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`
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
        UNIQUE (event_id, destinatario_email)
      )
    `);
    await queryRunner.query(`
      CREATE INDEX idx_notificacion_estado
        ON notificaciones.notificacion(estado, creado_en DESC)
    `);
    await queryRunner.query(`
      CREATE INDEX idx_notificacion_event_id
        ON notificaciones.notificacion(event_id)
    `);
  }

  async down(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query('DROP TABLE notificaciones.notificacion');
  }
}
