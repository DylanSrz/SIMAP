import { EstadoNotificacion } from '../domain/estado-notificacion';
import { Notificacion } from '../domain/notificacion';
import { EnviarNotificacion } from './enviar-notificacion';
import { RepositorioEnMemoria } from './pruebas/repositorio-en-memoria';
import { Correo } from './puertos/email-sender.port';

const AHORA = new Date('2026-12-30T14:00:00Z');

describe('EnviarNotificacion', () => {
  const enviar = jest.fn<Promise<string | null>, [Correo]>();
  let repositorio: RepositorioEnMemoria;
  let caso: EnviarNotificacion;
  let pendiente: Notificacion;

  const guardada = () => [...repositorio.guardadas.values()][0].datos;

  beforeEach(async () => {
    enviar.mockReset().mockResolvedValue('ses-1');
    repositorio = new RepositorioEnMemoria();
    caso = new EnviarNotificacion(repositorio, { enviar }, () => AHORA);

    const registro = await repositorio.guardarSiNoExiste(
      Notificacion.crear(
        {
          eventId: '5b1c0c2e-7a59-4a53-9d0c-0f6f0a3c1b11',
          routingKey: 'orden.asignada',
          destinatarioEmail: 'tecnico@planta.com',
          asunto: 'Te asignaron una orden',
          plantilla: 'orden-asignada',
          payload: { ordenId: 42 },
        },
        AHORA,
      ),
    );
    pendiente = registro.notificacion;
  });

  it('envía el correo y la guarda como ENVIADA', async () => {
    await caso.ejecutar(pendiente);

    expect(enviar).toHaveBeenCalledWith({
      destinatario: 'tecnico@planta.com',
      asunto: 'Te asignaron una orden',
      plantilla: 'orden-asignada',
      datos: { ordenId: 42 },
    });
    expect(guardada()).toMatchObject({
      estado: EstadoNotificacion.ENVIADA,
      intentos: 1,
      mensajeId: 'ses-1',
      enviadaEn: AHORA,
    });
  });

  it('si el proveedor falla, la guarda como FALLIDA con el motivo', async () => {
    enviar.mockRejectedValue(new Error('SES no responde'));

    const resultado = await caso.ejecutar(pendiente);

    expect(resultado.datos.estado).toBe(EstadoNotificacion.FALLIDA);
    expect(guardada()).toMatchObject({
      estado: EstadoNotificacion.FALLIDA,
      intentos: 1,
      ultimoError: 'SES no responde',
      enviadaEn: null,
    });
  });

  it('una FALLIDA se puede reintentar hasta que salga', async () => {
    enviar.mockRejectedValueOnce(new Error('SES no responde'));

    const fallida = await caso.ejecutar(pendiente);
    await caso.ejecutar(fallida);

    expect(guardada()).toMatchObject({
      estado: EstadoNotificacion.ENVIADA,
      intentos: 2,
      ultimoError: null,
    });
  });

  it('no vuelve a enviar una que ya se envió', async () => {
    const enviada = await caso.ejecutar(pendiente);
    const repetida = await caso.ejecutar(enviada);

    expect(repetida).toBe(enviada);
    expect(enviar).toHaveBeenCalledTimes(1);
  });

  it('si falla la base de datos tras enviar, no la marca como FALLIDA', async () => {
    const actualizar = jest
      .spyOn(repositorio, 'actualizar')
      .mockRejectedValue(new Error('sin conexión'));

    await expect(caso.ejecutar(pendiente)).rejects.toThrow('sin conexión');
    expect(actualizar).toHaveBeenCalledTimes(1);
    expect(guardada().estado).toBe(EstadoNotificacion.PENDIENTE);
  });
});
