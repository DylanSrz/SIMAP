import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import {
  Observable,
  Subject,
  catchError,
  finalize,
  map,
  of,
  shareReplay,
  takeUntil,
  tap,
  throwError,
  throwIfEmpty,
} from 'rxjs';
import { ErrorApi } from '../http/error-api';
import { AuthApi } from './auth.api';
import { SesionStore } from './sesion.store';

@Injectable({ providedIn: 'root' })
export class SesionService {
  private readonly api = inject(AuthApi);
  private readonly store = inject(SesionStore);
  private readonly router = inject(Router);

  private readonly cierre = new Subject<void>();
  private renovacion: Observable<string> | null = null;

  /**
   * Pide un token nuevo. Si varias peticiones lo necesitan a la vez, comparten
   * una sola renovación. Si el usuario cierra sesión mientras tanto, se descarta.
   */
  renovar(): Observable<string> {
    this.renovacion ??= this.api.renovar().pipe(
      takeUntil(this.cierre),
      throwIfEmpty(() => new Error('La sesión se cerró durante la renovación')),
      tap((sesion) => this.store.establecer(sesion)),
      map((sesion) => sesion.tokenAcceso),
      catchError((error: unknown) => {
        // Sin red o con el servidor caído la sesión puede seguir siendo válida.
        if (error instanceof ErrorApi && [401, 403].includes(error.estado)) {
          this.expirar();
        }
        return throwError(() => error);
      }),
      finalize(() => (this.renovacion = null)),
      shareReplay(1),
    );
    return this.renovacion;
  }

  /** Al recargar la página se pierde el token en memoria: intenta recuperarlo. */
  asegurar(): Observable<boolean> {
    if (this.store.autenticado()) {
      return of(true);
    }
    return this.renovar().pipe(
      map(() => true),
      catchError(() => of(false)),
    );
  }

  /** Cierra la sesión local aunque el servidor no responda. */
  cerrar(): void {
    this.cierre.next();
    this.api.cerrar().subscribe({ error: () => undefined });
    this.store.limpiar();
    void this.router.navigateByUrl('/ingresar');
  }

  /** La sesión ya no es válida: vuelve al ingreso y recuerda dónde estaba. */
  expirar(): void {
    if (!this.store.autenticado()) {
      return;
    }
    this.store.limpiar();
    void this.router.navigate(['/ingresar'], { queryParams: { volver: this.router.url } });
  }
}