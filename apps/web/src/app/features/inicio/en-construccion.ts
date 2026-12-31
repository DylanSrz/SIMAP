import { Component, input } from '@angular/core';
import { EstadoVacio } from '../../shared/ui/estados';

/** Ocupa la ruta de una sección hasta que llegue su pantalla. */
@Component({
  selector: 'simap-en-construccion',
  imports: [EstadoVacio],
  template: `
    <h1 class="mb-6 text-2xl font-bold">{{ seccion() }}</h1>
    <div class="rounded-xl border border-neutro/30 bg-blanco">
      <simap-estado-vacio
        titulo="Esta sección está en construcción"
        descripcion="Pronto podrás usarla desde aquí."
      />
    </div>
  `,
})
export class EnConstruccion {
  readonly seccion = input.required<string>();
}