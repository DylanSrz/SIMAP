import { NotificacionInvalidaError } from '../domain/errores';
import { EstadoNotificacion } from '../domain/estado-notificacion';
import { NuevaNotificacion } from '../domain/notificacion';
import { RepositorioEnMemoria } from './pruebas/repositorio-en-memoria';
import { RegistrarNotificacion } from './registrar-notificacion';

const AHORA = new Date('2026-12-30T14:00:00Z');

const nueva = (
  cambios: Partial<NuevaNotificacion> = {},
): NuevaNotificacion => ({
  eventId: '5b1c0c2e-7a59-4a53-9d0c-0f6f0a3c1b11',
  routingKey: 'orden.estado_cambiado',
  destinatarioEmail: 'tecnico@planta.com',
  asunto: 'La orden 42 cambió de estado',
  plantilla: 'orden-estado-cambiado',
  payload: { ordenId: 42 },
  ...cambios,
});

describe('RegistrarNotificacion', () => {
  let repositorio: RepositorioEnMemoria;
  let registrar: RegistrarNotificacion;

  beforeEach(() => {
    repositorio = new RepositorioEnMemoria();
    registrar = new RegistrarNotificacion(repositorio, () => AHORA);
  });

  it('guarda una notificación nueva como PENDIENTE', async () => {
    const { notificacion, esNueva } = await registrar.ejecutar(nueva());

    expect(esNueva).toBe(true);
    expect(notificacion.datos).toMatchObject({
      id: '1',
      estado: EstadoNotificacion.PENDIENTE,
      creadoEn: AHORA,
    });
    expect(repositorio.guardadas.size).toBe(1);
  });

  it('si el evento se repite, devuelve la existente y no crea otra', async () => {
    const primera = await registrar.ejecutar(nueva());
    const repetida = await registrar.ejecutar(
      nueva({ destinatarioEmail: 'TECNICO@planta.com' }),
    );

    expect(repetida.esNueva).toBe(false);
    expect(repetida.notificacion).toBe(primera.notificacion);
    expect(repositorio.guardadas.size).toBe(1);
  });

  it('un mismo evento puede avisar a varios destinatarios', async () => {
    await registrar.ejecutar(nueva());
    const otra = await registrar.ejecutar(
      nueva({ destinatarioEmail: 'supervisor@planta.com' }),
    );

    expect(otra.esNueva).toBe(true);
    expect(repositorio.guardadas.size).toBe(2);
  });

  it('no guarda nada si los datos no son válidos', async () => {
    await expect(
      registrar.ejecutar(nueva({ destinatarioEmail: 'sin-arroba' })),
    ).rejects.toThrow(NotificacionInvalidaError);

    expect(repositorio.guardadas.size).toBe(0);
  });

  it('propaga el fallo de la base de datos para que el evento se reintente', async () => {
    jest
      .spyOn(repositorio, 'guardarSiNoExiste')
      .mockRejectedValue(new Error('sin conexión'));

    await expect(registrar.ejecutar(nueva())).rejects.toThrow('sin conexión');
  });
});
