import { Component } from '@angular/core';
import { Aviso } from '../../shared/ui/aviso';

/**
 * Destino de los guards y del cierre de sesión. El formulario llega con su propia
 * historia y usará `SesionService.ingresar()`.
 */
@Component({
  selector: 'simap-ingreso',
  imports: [Aviso],
  template: `
    <main class="grid min-h-dvh place-items-center bg-noche p-4">
      <section class="w-full max-w-sm rounded-xl bg-blanco p-6">
        <p class="text-2xl font-bold tracking-wide text-noche">SIMAP</p>
        <h1 class="mt-4 mb-3 text-lg font-semibold">Ingresar</h1>
        <simap-aviso>El inicio de sesión todavía no está disponible.</simap-aviso>
      </section>
    </main>
  `,
})
export class Ingreso {}
