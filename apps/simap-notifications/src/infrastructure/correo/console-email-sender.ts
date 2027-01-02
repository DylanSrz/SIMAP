import { randomUUID } from 'node:crypto';
import { Injectable, Logger } from '@nestjs/common';
import {
  Correo,
  EmailSenderPort,
} from '../../application/puertos/email-sender.port';

/**
 * Solo para desarrollo: escribe el correo en la consola en vez de enviarlo.
 * Muestra todos los datos, incluido el enlace de activación de la cuenta, así
 * que no debe usarse en producción.
 */
@Injectable()
export class ConsoleEmailSender extends EmailSenderPort {
  private readonly logger = new Logger(ConsoleEmailSender.name);

  enviar(correo: Correo): Promise<string> {
    const mensajeId = `consola-${randomUUID()}`;
    this.logger.log(
      [
        `Correo ${mensajeId}`,
        `  Para:      ${correo.destinatario}`,
        `  Asunto:    ${correo.asunto}`,
        `  Plantilla: ${correo.plantilla}`,
        `  Datos:     ${JSON.stringify(correo.datos)}`,
      ].join('\n'),
    );
    return Promise.resolve(mensajeId);
  }
}
