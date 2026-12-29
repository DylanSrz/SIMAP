import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { SIN_TOKEN } from '../http/contexto-http';
import { SesionService } from './sesion.service';
import { SesionStore } from './sesion.store';

/**
 * Agrega el JWT a las peticiones de la API. Ante un 401 renueva el token y repite
 * la petición una vez; si vuelve a fallar con 401, da la sesión por terminada.
 */
export const authInterceptor: HttpInterceptorFn = (peticion, siguiente) => {
  // El token nunca sale hacia otros dominios, por ejemplo una URL firmada de S3.
  const esDeLaApi = peticion.url.startsWith(`${environment.apiUrl}/`);
  if (!esDeLaApi || peticion.context.get(SIN_TOKEN)) {
    return siguiente(peticion);
  }

  const store = inject(SesionStore);
  const sesion = inject(SesionService);
  const tokenEnviado = store.token();

  return siguiente(conToken(peticion, tokenEnviado)).pipe(
    catchError((error: unknown) => {
      if (!es401(error) || tokenEnviado === null) {
        return throwError(() => error);
      }
      const reintentar = (token: string) =>
        siguiente(conToken(peticion, token)).pipe(
          catchError((segundoError: unknown) => {
            if (es401(segundoError)) {
              sesion.expirar();
            }
            return throwError(() => segundoError);
          }),
        );

      // Otra petición pudo renovar el token mientras esta esperaba respuesta.
      const tokenActual = store.token();
      if (tokenActual !== null && tokenActual !== tokenEnviado) {
        return reintentar(tokenActual);
      }
      // Si el usuario cerró sesión mientras tanto, no se abre otra.
      if (tokenActual === null) {
        return throwError(() => error);
      }
      return sesion.renovar().pipe(
        // Un fallo de la renovación se informa con el 401 original.
        catchError(() => throwError(() => error)),
        switchMap(reintentar),
      );
    }),
  );
};

function conToken(peticion: HttpRequest<unknown>, token: string | null): HttpRequest<unknown> {
  return token === null
    ? peticion
    : peticion.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
}

function es401(error: unknown): boolean {
  return error instanceof HttpErrorResponse && error.status === 401;
}