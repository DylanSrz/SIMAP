import { Notificacion } from '../../domain/notificacion';
import {
  NotificacionRepositoryPort,
  ResultadoRegistro,
} from '../puertos/notificacion-repository.port';

/** Doble de prueba: cumple el contrato del puerto sin base de datos. */
export class RepositorioEnMemoria extends NotificacionRepositoryPort {
  readonly guardadas = new Map<string, Notificacion>();

  guardarSiNoExiste(notificacion: Notificacion): Promise<ResultadoRegistro> {
    const { eventId, destinatarioEmail } = notificacion.datos;
    const clave = `${eventId}|${destinatarioEmail}`;

    const existente = this.guardadas.get(clave);
    if (existente) {
      return Promise.resolve({ notificacion: existente, esNueva: false });
    }

    const guardada = Notificacion.desdePersistencia({
      ...notificacion.datos,
      id: String(this.guardadas.size + 1),
    });
    this.guardadas.set(clave, guardada);
    return Promise.resolve({ notificacion: guardada, esNueva: true });
  }
}
