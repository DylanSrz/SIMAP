import { Column, Entity, PrimaryGeneratedColumn } from 'typeorm';
import { EstadoNotificacion } from '../../domain/estado-notificacion';

/** Representa la fila de la tabla. Las reglas viven en domain/notificacion.ts */
@Entity({ name: 'notificacion' })
export class NotificacionOrmEntity {
  // PostgreSQL devuelve BIGINT como texto: un number perdería precisión.
  @PrimaryGeneratedColumn({ type: 'bigint' })
  id!: string;

  @Column({ name: 'event_id', type: 'uuid' })
  eventId!: string;

  @Column({ name: 'routing_key', type: 'varchar', length: 80 })
  routingKey!: string;

  @Column({ name: 'destinatario_email', type: 'varchar', length: 150 })
  destinatarioEmail!: string;

  @Column({ name: 'usuario_id_ref', type: 'bigint', nullable: true })
  usuarioIdRef!: string | null;

  @Column({ type: 'varchar', length: 200 })
  asunto!: string;

  @Column({ type: 'varchar', length: 80 })
  plantilla!: string;

  @Column({ type: 'jsonb' })
  payload!: Record<string, unknown>;

  @Column({ type: 'varchar', length: 20 })
  estado!: EstadoNotificacion;

  @Column({ type: 'smallint' })
  intentos!: number;

  @Column({ name: 'ultimo_error', type: 'text', nullable: true })
  ultimoError!: string | null;

  @Column({
    name: 'message_id_ses',
    type: 'varchar',
    length: 120,
    nullable: true,
  })
  mensajeId!: string | null;

  @Column({ name: 'enviada_en', type: 'timestamptz', nullable: true })
  enviadaEn!: Date | null;

  @Column({ name: 'creado_en', type: 'timestamptz' })
  creadoEn!: Date;
}
