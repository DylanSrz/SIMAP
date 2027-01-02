import { Route, Routes } from '@angular/router';
import { permisoGuard, sesionGuard } from './core/auth/guards';
import { SECCIONES } from './core/navegacion/secciones';
import { rutasDesarrollo } from './desarrollo/desarrollo.routes';
import { inicioGuard } from './features/inicio/inicio.guard';

type RutaSeccion = (typeof SECCIONES)[number]['ruta'];

/**
 * Pantallas ya construidas. Una sección que no esté aquí muestra "en construcción".
 * Ejemplo: `maquinas: () => import('./features/maquinas/maquinas.routes').then((m) => m.rutas)`
 */
const PANTALLAS: Partial<Record<RutaSeccion, Route['loadChildren']>> = {};

const rutasSecciones: Routes = SECCIONES.map(({ ruta, etiqueta, permisos }) => {
  const loadChildren = PANTALLAS[ruta];
  return {
    path: ruta,
    title: `${etiqueta} · SIMAP`,
    canActivate: [permisoGuard(permisos)],
    ...(loadChildren
      ? { loadChildren }
      : {
          loadComponent: () =>
            import('./features/inicio/en-construccion').then((m) => m.EnConstruccion),
        }),
  };
});

export const routes: Routes = [
  ...rutasDesarrollo,
  {
    path: 'ingresar',
    title: 'Ingresar · SIMAP',
    loadComponent: () => import('./features/acceso/ingreso').then((m) => m.Ingreso),
  },
  {
    path: '',
    canActivate: [sesionGuard],
    loadComponent: () => import('./layouts/principal/principal').then((m) => m.Principal),
    children: [
      { path: '', pathMatch: 'full', canActivate: [inicioGuard], children: [] },
      ...rutasSecciones,
      {
        path: 'sin-permiso',
        title: 'Sin permiso · SIMAP',
        loadComponent: () => import('./features/acceso/sin-permiso').then((m) => m.SinPermiso),
      },
    ],
  },
  {
    path: '**',
    title: 'Página no encontrada · SIMAP',
    loadComponent: () => import('./features/acceso/no-encontrada').then((m) => m.NoEncontrada),
  },
];
