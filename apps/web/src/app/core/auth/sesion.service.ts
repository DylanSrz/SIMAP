import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, map } from 'rxjs';
import { AuthApi } from './auth.api';
import { permisosDelToken } from './jwt';
import { Credenciales } from './sesion.model';
import { SesionStore } from './sesion.store';

@Injectable({ providedIn: 'root' })
export class SesionService {
  private readonly api = inject(AuthApi);
  private readonly store = inject(SesionStore);
  private readonly router = inject(Router);

  ingresar(credenciales: Credenciales): Observable<void> {
    return this.api
      .ingresar(credenciales)
      .pipe(
        map(({ token }) => this.store.establecer({ token, permisos: permisosDelToken(token) })),
      );
  }

  /** simap-core no guarda sesiones: basta con olvidar el token. */
  cerrar(): void {
    this.store.limpiar();
    void this.router.navigateByUrl('/ingresar');
  }

  /** El token venció o no es válido: vuelve al ingreso y recuerda dónde estaba. */
  expirar(): void {
    this.store.limpiar();
    void this.router.navigate(['/ingresar'], { queryParams: { volver: this.router.url } });
  }
}
