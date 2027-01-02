import { Component, input, output } from '@angular/core';
import { Boton } from './boton';
import { Icono, NombreIcono } from './icono';

const CAJA = 'flex flex-col items-center justify-center gap-3 px-6 py-12 text-center';

@Component({
  selector: 'simap-estado-carga',
  host: { class: CAJA, role: 'status' },
  template: `
    <span
      class="size-8 animate-spin rounded-full border-4 border-primario border-r-transparent"
      aria-hidden="true"
    ></span>
    <p class="text-sm">{{ mensaje() }}</p>
  `,
})
export class EstadoCarga {
  readonly mensaje = input('Cargando…');
}

/** Sin datos. El contenido proyectado es la acción para salir de ese estado. */
@Component({
  selector: 'simap-estado-vacio',
  imports: [Icono],
  host: { class: CAJA },
  template: `
    <simap-icono [nombre]="icono()" class="size-10 text-neutro" />
    <p class="text-base font-semibold">{{ titulo() }}</p>
    @if (descripcion()) {
      <p class="max-w-prose text-sm">{{ descripcion() }}</p>
    }
    <ng-content />
  `,
})
export class EstadoVacio {
  readonly titulo = input.required<string>();
  readonly descripcion = input<string>();
  readonly icono = input<NombreIcono>('vacio');
}

@Component({
  selector: 'simap-estado-error',
  imports: [Boton, Icono],
  host: { class: CAJA, role: 'alert' },
  template: `
    <simap-icono nombre="alerta" class="size-10 text-alerta" />
    <p class="max-w-prose text-sm">{{ mensaje() }}</p>
    <button simapBoton type="button" variante="secundario" (click)="reintentar.emit()">
      Reintentar
    </button>
  `,
})
export class EstadoError {
  readonly mensaje = input.required<string>();
  readonly reintentar = output<void>();
}
