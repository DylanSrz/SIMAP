import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { SesionStore } from '../../core/auth/sesion.store';
import { SECCIONES } from '../../core/navegacion/secciones';

/** Lleva a la primera sección permitida: no todos los roles ven el dashboard. */
export const inicioGuard: CanActivateFn = () => {
  const sesion = inject(SesionStore);
  const primera = SECCIONES.find((seccion) => sesion.tieneAlguno(seccion.permisos));
  return inject(Router).createUrlTree(['/', primera?.ruta ?? 'sin-permiso']);
};