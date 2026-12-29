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
    super(MENSAJES[original.status] ?? MENSAJE_GENERAL, { cause: original });
    this.estado = original.status;
  }
}