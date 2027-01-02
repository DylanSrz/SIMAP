import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';
import { ErrorApi } from './error-api';

/** Traduce los errores HTTP a ErrorApi. Debe ser el primer interceptor de la lista. */
export const errorInterceptor: HttpInterceptorFn = (peticion, siguiente) =>
  siguiente(peticion).pipe(
    catchError((error: unknown) =>
      throwError(() => (error instanceof HttpErrorResponse ? new ErrorApi(error) : error)),
    ),
  );
