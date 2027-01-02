import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { EstadoVacio } from '../../shared/ui/estados';

@Component({
  selector: 'simap-no-encontrada',
  imports: [EstadoVacio, RouterLink],
  template: `
    <main class="grid min-h-dvh place-items-center">
      <h1 class="sr-only">Página no encontrada</h1>
      <simap-estado-vacio titulo="No encontramos esta página" descripcion="Revisa la dirección.">
        <a routerLink="/" class="py-3 font-semibold text-primario-oscuro underline">Ir al inicio</a>
      </simap-estado-vacio>
    </main>
  `,
})
export class NoEncontrada {}
