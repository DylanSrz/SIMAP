import { NotificacionInvalidaError, TransicionInvalidaError } from './errores';
import { EstadoNotificacion } from './estado-notificacion';
import { Notificacion, NuevaNotificacion } from './notificacion';

const { PENDIENTE, ENVIADA, FALLIDA, DLQ } = EstadoNotificacion;
const AHORA = new Date('2026-12-30T14:00:00Z');

const nueva = (
  cambios: Partial<NuevaNotificacion> = {},
): NuevaNotificacion => ({
  eventId: '5b1c0c2e-7a59-4a53-9d0c-0f6f0a3c1b11',
  routingKey: 'orden.asignada',
  destinatarioEmail: 'tecnico@planta.com',
  asunto: 'Te asignaron una orden',
  plantilla: 'orden-asignada',
  payload: { ordenId: 42 },
  ...cambios,
});

const enEstado = (estado: EstadoNotificacion): Notificacion =>
  Notificacion.desdePersistencia({
    ...Notificacion.crear(nueva(), AHORA).datos,
    id: '1',
    estado,
  });

describe('Notificacion', () => {
  describe('crear', () => {
    it('nace PENDIENTE, sin intentos y sin id', () => {
      const { datos } = Notificacion.crear(nueva(), AHORA);

      expect(datos).toMatchObject({
        id: null,
        estado: PENDIENTE,
        intentos: 0,
        usuarioIdRef: null,
        enviadaEn: null,
        creadoEn: AHORA,
      });
    });

    it('normaliza el evento y el correo, que evitan los duplicados', () => {
      const { datos } = Notificacion.crear(
        nueva({
          eventId: '5B1C0C2E-7A59-4A53-9D0C-0F6F0A3C1B11',
          destinatarioEmail: ' Tecnico@Planta.com ',
        }),
        AHORA,
      );

      expect(datos.eventId).toBe('5b1c0c2e-7a59-4a53-9d0c-0f6f0a3c1b11');
      expect(datos.destinatarioEmail).toBe('tecnico@planta.com');
    });

    it.each<[string, Partial<NuevaNotificacion>]>([
      ['eventId que no es UUID', { eventId: '5b1c' }],
      ['correo sin arroba', { destinatarioEmail: 'tecnico.planta.com' }],
      ['correo muy largo', { destinatarioEmail: `${'a'.repeat(150)}@p.com` }],
      ['routingKey vacía', { routingKey: '' }],
      ['asunto en blanco', { asunto: '   ' }],
      ['asunto muy largo', { asunto: 'a'.repeat(201) }],
      ['plantilla vacía', { plantilla: '' }],
    ])('rechaza %s', (_caso, cambios) => {
      expect(() => Notificacion.crear(nueva(cambios), AHORA)).toThrow(
        NotificacionInvalidaError,
      );
    });
  });

  describe('cambios de estado', () => {
    const acciones: Record<string, (n: Notificacion) => Notificacion> = {
      [ENVIADA]: (n) => n.marcarEnviada('ses-1', AHORA),
      [FALLIDA]: (n) => n.marcarFallida('SES no responde'),
      [DLQ]: (n) => n.moverADlq(),
    };

    it.each([
      [PENDIENTE, ENVIADA],
      [PENDIENTE, FALLIDA],
      [FALLIDA, ENVIADA],
      [FALLIDA, FALLIDA],
      [FALLIDA, DLQ],
    ])('permite %s → %s', (actual, nuevo) => {
      expect(acciones[nuevo](enEstado(actual)).datos.estado).toBe(nuevo);
    });

    it.each([
      [PENDIENTE, DLQ],
      [ENVIADA, ENVIADA],
      [ENVIADA, FALLIDA],
      [ENVIADA, DLQ],
      [DLQ, ENVIADA],
      [DLQ, FALLIDA],
      [DLQ, DLQ],
    ])('impide %s → %s', (actual, nuevo) => {
      expect(() => acciones[nuevo](enEstado(actual))).toThrow(
        TransicionInvalidaError,
      );
    });

    it.each([
      [PENDIENTE, true],
      [FALLIDA, true],
      [ENVIADA, false],
      [DLQ, false],
    ])('en %s, sePuedeEnviar es %s', (estado, esperado) => {
      expect(enEstado(estado).sePuedeEnviar).toBe(esperado);
    });

    it('cuenta cada intento y limpia el error al lograr el envío', () => {
      const fallida = Notificacion.crear(nueva(), AHORA)
        .marcarFallida('timeout')
        .marcarFallida('SES no responde');

      expect(fallida.datos).toMatchObject({
        intentos: 2,
        ultimoError: 'SES no responde',
      });
      expect(fallida.marcarEnviada('ses-1', AHORA).datos).toMatchObject({
        intentos: 3,
        ultimoError: null,
        mensajeId: 'ses-1',
        enviadaEn: AHORA,
      });
    });

    it('al pasar a DLQ conserva los intentos y el último error', () => {
      const enDlq = Notificacion.crear(nueva(), AHORA)
        .marcarFallida('timeout')
        .moverADlq();

      expect(enDlq.datos).toMatchObject({
        intentos: 1,
        ultimoError: 'timeout',
      });
    });

    it('no modifica la notificación original', () => {
      const original = Notificacion.crear(nueva(), AHORA);
      original.marcarEnviada('ses-1', AHORA);

      expect(original.datos.estado).toBe(PENDIENTE);
    });
  });
});
