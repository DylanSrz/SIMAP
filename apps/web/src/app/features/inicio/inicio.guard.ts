import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { SesionStore } from '../../core/auth/sesion.store';
import { SECCIONES } from '../../core/navegacion/secciones';

/**
 * Lleva al panel o, si el usuario no lo ve, a su primera sección. El asistente va
 * primero en el menú, pero no es una página de inicio.
 */
export const inicioGuard: CanActivateFn = () => {
  const sesion = inject(SesionStore);
  const inicio = SECCIONES.find(
    (seccion) => seccion.ruta !== 'asistente' && sesion.tieneAlguno(seccion.permisos),
  );
  return inject(Router).createUrlTree(['/', inicio?.ruta ?? 'sin-permiso']);
};
