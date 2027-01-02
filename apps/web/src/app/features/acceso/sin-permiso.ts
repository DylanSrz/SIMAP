import { Component } from '@angular/core';
import { EstadoVacio } from '../../shared/ui/estados';

@Component({
  selector: 'simap-sin-permiso',
  imports: [EstadoVacio],
  template: `
    <h1 class="sr-only">Sin permiso</h1>
    <simap-estado-vacio
      icono="escudo"
      titulo="No tienes permiso para ver esta página"
      descripcion="Si lo necesitas para tu trabajo, pídelo al administrador de SIMAP en tu planta."
    />
  `,
})
export class SinPermiso {}
