import { NotificacionInvalidaError, TransicionInvalidaError } from './errores';
import { EstadoNotificacion, puedePasarA } from './estado-notificacion';

export interface NuevaNotificacion {
  eventId: string;
  routingKey: string;
  destinatarioEmail: string;
  usuarioIdRef?: string | null;
  asunto: string;
  plantilla: string;
  payload: Record<string, unknown>;
}

export interface DatosNotificacion extends Required<NuevaNotificacion> {
  /** null hasta que la base de datos lo asigna. */
  id: string | null;
  estado: EstadoNotificacion;
  intentos: number;
  ultimoError: string | null;
  /** Identificador que devuelve el proveedor de correo. */
  mensajeId: string | null;
  enviadaEn: Date | null;
  creadoEn: Date;
}

const FORMATO_UUID =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const FORMATO_EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Correo para un destinatario originado por un evento. Es inmutable. */
export class Notificacion {
  private constructor(readonly datos: Readonly<DatosNotificacion>) {}

  static crear(nueva: NuevaNotificacion, ahora: Date): Notificacion {
    // Se normalizan porque juntos forman la clave que evita correos duplicados.
    const eventId = nueva.eventId.trim().toLowerCase();
    const destinatarioEmail = nueva.destinatarioEmail.trim().toLowerCase();

    if (!FORMATO_UUID.test(eventId)) {
      throw new NotificacionInvalidaError('eventId debe ser un UUID');
    }
    if (
      destinatarioEmail.length > 150 ||
      !FORMATO_EMAIL.test(destinatarioEmail)
    ) {
      throw new NotificacionInvalidaError(
        'El correo del destinatario no es válido',
      );
    }

    return new Notificacion({
      id: null,
      eventId,
      routingKey: textoObligatorio('routingKey', nueva.routingKey, 80),
      destinatarioEmail,
      usuarioIdRef: nueva.usuarioIdRef ?? null,
      asunto: textoObligatorio('asunto', nueva.asunto, 200),
      plantilla: textoObligatorio('plantilla', nueva.plantilla, 80),
      payload: nueva.payload,
      estado: EstadoNotificacion.PENDIENTE,
      intentos: 0,
      ultimoError: null,
      mensajeId: null,
      enviadaEn: null,
      creadoEn: ahora,
    });
  }

  /** Reconstruye una notificación ya guardada, sin volver a validarla. */
  static desdePersistencia(datos: DatosNotificacion): Notificacion {
    return new Notificacion(datos);
  }

  /** false si ya se envió o si se agotaron los reintentos. */
  get sePuedeEnviar(): boolean {
    return puedePasarA(this.datos.estado, EstadoNotificacion.ENVIADA);
  }

  marcarEnviada(mensajeId: string | null, ahora: Date): Notificacion {
    return this.pasarA(EstadoNotificacion.ENVIADA, {
      intentos: this.datos.intentos + 1,
      mensajeId,
      enviadaEn: ahora,
      ultimoError: null,
    });
  }

  marcarFallida(motivo: string): Notificacion {
    return this.pasarA(EstadoNotificacion.FALLIDA, {
      intentos: this.datos.intentos + 1,
      ultimoError: motivo,
    });
  }

  /** Se agotaron los reintentos. No suma intento: aquí no se envía nada. */
  moverADlq(): Notificacion {
    return this.pasarA(EstadoNotificacion.DLQ, {});
  }

  private pasarA(
    nuevo: EstadoNotificacion,
    cambios: Partial<DatosNotificacion>,
  ): Notificacion {
    if (!puedePasarA(this.datos.estado, nuevo)) {
      throw new TransicionInvalidaError(this.datos.estado, nuevo);
    }
    return new Notificacion({ ...this.datos, ...cambios, estado: nuevo });
  }
}

function textoObligatorio(campo: string, valor: string, maximo: number) {
  const texto = valor.trim();
  if (texto === '' || texto.length > maximo) {
    throw new NotificacionInvalidaError(
      `${campo} es obligatorio y admite máximo ${maximo} caracteres`,
    );
  }
  return texto;
}
