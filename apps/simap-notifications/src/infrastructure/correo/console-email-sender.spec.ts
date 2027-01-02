import { Logger } from '@nestjs/common';
import { ConsoleEmailSender } from './console-email-sender';

describe('ConsoleEmailSender', () => {
  it('escribe el correo en la consola y devuelve un identificador', async () => {
    const log = jest.spyOn(Logger.prototype, 'log').mockImplementation();

    const mensajeId = await new ConsoleEmailSender().enviar({
      destinatario: 'tecnico@planta.com',
      asunto: 'Te asignaron una orden',
      plantilla: 'orden-asignada',
      datos: { ordenId: 42 },
    });

    expect(mensajeId).toMatch(/^consola-/);
    const texto = String(log.mock.calls[0][0]);
    expect(texto).toContain('tecnico@planta.com');
    expect(texto).toContain('Te asignaron una orden');
    expect(texto).toContain('{"ordenId":42}');
  });
});
