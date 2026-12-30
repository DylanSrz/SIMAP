import { Notificacion, NuevaNotificacion } from '../domain/notificacion';
import {
  NotificacionRepositoryPort,
  ResultadoRegistro,
} from './puertos/notificacion-repository.port';

export class RegistrarNotificacion {
  constructor(
    private readonly repositorio: NotificacionRepositoryPort,
    private readonly ahora: () => Date = () => new Date(),
  ) {}

  async ejecutar(nueva: NuevaNotificacion): Promise<ResultadoRegistro> {
    const notificacion = Notificacion.crear(nueva, this.ahora());
    return this.repositorio.guardarSiNoExiste(notificacion);
  }
}
