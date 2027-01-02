import { Component } from '@angular/core';
import { EstadoVacio } from '../../shared/ui/estados';

/** Ocupa la ruta de una sección hasta que llegue su pantalla. */
@Component({
  selector: 'simap-en-construccion',
  imports: [EstadoVacio],
  template: `
    <div class="rounded-xl border border-borde bg-blanco">
      <simap-estado-vacio
        titulo="Esta sección está en construcción"
        descripcion="Pronto podrás usarla desde aquí."
      />
    </div>
  `,
})
export class EnConstruccion {}
