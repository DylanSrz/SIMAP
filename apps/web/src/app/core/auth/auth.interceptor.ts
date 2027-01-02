import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { SesionService } from './sesion.service';
import { SesionStore } from './sesion.store';

/**
 * Agrega el JWT a las peticiones de la API y, ante un 401, da la sesión por terminada.
 * El token no sale hacia el login ni hacia otros dominios, por ejemplo una URL firmada de S3.
 */
export const authInterceptor: HttpInterceptorFn = (peticion, siguiente) => {
  const store = inject(SesionStore);
  const sesion = inject(SesionService);
  const token = store.token();

  if (token === null || !peticion.url.startsWith(`${environment.apiUrl}/`)) {
    return siguiente(peticion);
  }

  return siguiente(peticion.clone({ setHeaders: { Authorization: `Bearer ${token}` } })).pipe(
    tap({
      error: (error: unknown) => {
        const es401 = error instanceof HttpErrorResponse && error.status === 401;
        // Un 401 que llega tarde no debe cerrar una sesión más nueva.
        if (es401 && store.token() === token) {
          sesion.expirar();
        }
      },
    }),
  );
};
