import { Notificacion } from '../domain/notificacion';
import { EmailSenderPort } from './puertos/email-sender.port';
import { NotificacionRepositoryPort } from './puertos/notificacion-repository.port';

export class EnviarNotificacion {
  constructor(
    private readonly repositorio: NotificacionRepositoryPort,
    private readonly correo: EmailSenderPort,
    private readonly ahora: () => Date = () => new Date(),
  ) {}

  /** Devuelve la notificación con el resultado: ENVIADA o FALLIDA. */
  async ejecutar(notificacion: Notificacion): Promise<Notificacion> {
    // Un evento repetido puede traer una notificación que ya se envió.
    if (!notificacion.sePuedeEnviar) {
      return notificacion;
    }

    const resultado = await this.intentarEnvio(notificacion);
    await this.repositorio.actualizar(resultado);
    return resultado;
  }

  private async intentarEnvio(
    notificacion: Notificacion,
  ): Promise<Notificacion> {
    const { destinatarioEmail, asunto, plantilla, payload } =
      notificacion.datos;
    try {
      const mensajeId = await this.correo.enviar({
        destinatario: destinatarioEmail,
        asunto,
        plantilla,
        datos: payload,
      });
      return notificacion.marcarEnviada(mensajeId, this.ahora());
    } catch (error) {
      return notificacion.marcarFallida(
        error instanceof Error ? error.message : String(error),
      );
    }
  }
}
