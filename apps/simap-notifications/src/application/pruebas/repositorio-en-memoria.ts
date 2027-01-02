import { Notificacion } from '../../domain/notificacion';
import {
  NotificacionRepositoryPort,
  ResultadoRegistro,
} from '../puertos/notificacion-repository.port';

/** Doble de prueba: cumple el contrato del puerto sin base de datos. */
export class RepositorioEnMemoria extends NotificacionRepositoryPort {
  readonly guardadas = new Map<string, Notificacion>();

  guardarSiNoExiste(notificacion: Notificacion): Promise<ResultadoRegistro> {
    const clave = claveDe(notificacion);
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

  actualizar(notificacion: Notificacion): Promise<void> {
    this.guardadas.set(claveDe(notificacion), notificacion);
    return Promise.resolve();
  }
}

function claveDe({ datos }: Notificacion): string {
  return `${datos.eventId}|${datos.destinatarioEmail}`;
}
