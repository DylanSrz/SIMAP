import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { Permiso } from './permisos';
import { SesionService } from './sesion.service';
import { SesionStore } from './sesion.store';

/** Exige sesión iniciada. Va en la ruta padre de todo lo privado. */
export const sesionGuard: CanActivateFn = (_ruta, estado) => {
  const router = inject(Router);
  return inject(SesionService)
    .asegurar()
    .pipe(
      map(
        (activa) =>
          activa || router.createUrlTree(['/ingresar'], { queryParams: { volver: estado.url } }),
      ),
    );
};

/**
 * Exige al menos uno de los permisos. Recibe permisos y no roles porque los roles
 * los edita el administrador. El backend debe validar lo mismo: este guard solo
 * evita mostrar pantallas que no corresponden.
 */
export function permisoGuard(permisos: readonly Permiso[]): CanActivateFn {
  return () =>
    inject(SesionStore).tieneAlguno(permisos) || inject(Router).createUrlTree(['/sin-permiso']);
}