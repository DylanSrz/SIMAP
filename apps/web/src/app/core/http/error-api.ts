import { HttpErrorResponse } from '@angular/common/http';

const MENSAJES: Readonly<Record<number, string>> = {
  0: 'No hay conexión con el servidor. Revisa tu red e inténtalo de nuevo.',
  400: 'Hay datos que no son válidos. Revísalos e inténtalo de nuevo.',
  401: 'Tu sesión terminó. Ingresa de nuevo.',
  403: 'No tienes permiso para hacer esto.',
  404: 'No encontramos lo que buscas.',
  409: 'El registro cambió o ya existe. Actualiza la página e inténtalo de nuevo.',
  429: 'Llegaste al límite de consultas. Espera un momento e inténtalo de nuevo.',
};

const MENSAJE_GENERAL = 'Algo falló en el servidor. Inténtalo de nuevo en unos minutos.';

/** Error de la API con un mensaje listo para mostrar al usuario. */
export class ErrorApi extends Error {
  override readonly name = 'ErrorApi';
  readonly estado: number;

  constructor(readonly original: HttpErrorResponse) {
    super(mensajePara(original), { cause: original });
    this.estado = original.status;
  }
}

/** simap-core explica los rechazos 4xx en `mensaje`. Los 5xx no dan detalles al usuario. */
function mensajePara({ status, error }: HttpErrorResponse): string {
  const mensaje = (error as { mensaje?: unknown } | null)?.mensaje;
  if (status >= 400 && status < 500 && typeof mensaje === 'string') {
    return mensaje;
  }
  return MENSAJES[status] ?? MENSAJE_GENERAL;
}
