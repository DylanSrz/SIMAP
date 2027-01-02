import { Routes } from '@angular/router';

export const rutasDesarrollo: Routes = [
  {
    path: 'desarrollo',
    title: 'Componentes base · SIMAP',
    loadComponent: () => import('./catalogo').then((m) => m.Catalogo),
  },
];
