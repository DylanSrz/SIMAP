import { Notificacion } from '../../domain/notificacion';

export interface ResultadoRegistro {
  notificacion: Notificacion;
  /** false si ya había una para el mismo evento y destinatario. */
  esNueva: boolean;
}

/** Clase abstracta y no interface: NestJS la usa como token de inyección. */
export abstract class NotificacionRepositoryPort {
  /**
   * Guarda la notificación o devuelve la que ya existe para el mismo
   * (eventId, destinatarioEmail). Debe ser atómico: dos llamadas simultáneas
   * no pueden crear dos filas.
   */
  abstract guardarSiNoExiste(
    notificacion: Notificacion,
  ): Promise<ResultadoRegistro>;

  /** Guarda el nuevo estado de una notificación que ya existe. */
  abstract actualizar(notificacion: Notificacion): Promise<void>;
}
