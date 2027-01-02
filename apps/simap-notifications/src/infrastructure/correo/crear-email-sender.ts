import { EmailSenderPort } from '../../application/puertos/email-sender.port';
import { ConsoleEmailSender } from './console-email-sender';

/** Elige el adaptador de correo según el entorno. */
export function crearEmailSender(entorno: string | undefined): EmailSenderPort {
  if (entorno === 'production') {
    throw new Error(
      'Falta el adaptador de correo de producción (Amazon SES): el de consola expone datos en los logs',
    );
  }
  return new ConsoleEmailSender();
}
