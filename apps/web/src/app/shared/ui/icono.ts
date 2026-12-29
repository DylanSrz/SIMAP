import { Component, computed, input } from '@angular/core';

/** Trazos en una cuadrícula de 24 × 24. */
const TRAZOS = {
  alerta: 'M12 4 2.5 20h19zM12 10v4M12 17v.01',
  area: 'M12 21c4-4.4 7-7.6 7-11a7 7 0 1 0-14 0c0 3.4 3 6.6 7 11M12 12.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5',
  cerrar: 'm6 6 12 12M18 6 6 18',
  documento: 'M6 3h8l4 4v14H6zM14 3v4h4M9 12h6M9 16h6',
  escudo: 'm12 3 8 3v6c0 4.5-3.3 7.8-8 9-4.7-1.2-8-4.5-8-9V6zM9 12l2 2 4-4',
  exito: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18M8 12l3 3 5-6',
  historial: 'M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5M12 7v5l3 2',
  info: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18M12 11v5M12 8v.01',
  menu: 'M4 6h16M4 12h16M4 18h16',
  motor: 'M4 8h12v9H4zM16 11h5v3h-5M7 8V5h6v3M8 11v3M12 11v3M3 20h14',
  orden: 'M9 3h6v4H9zM9 5H6v16h12V5h-3M9 14l2 2 4-4',
  salir: 'M14 4H5v16h9M10 12h11M17 8l4 4-4 4',
  tablero: 'M4 4h7v9H4zM13 4h7v5h-7zM13 11h7v9h-7zM4 15h7v5H4z',
  usuarios:
    'M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7M2.5 20c0-3.5 2.9-6 6.5-6s6.5 2.5 6.5 6M16 4.3a3.5 3.5 0 0 1 0 6.4M18 14.4c2.1.8 3.5 2.9 3.5 5.6',
  vacio: 'm4 13 3-8h10l3 8v6H4zM4 13h5l1 2h4l1-2h5',
} as const;

export type NombreIcono = keyof typeof TRAZOS;

/** Icono decorativo: el texto accesible lo pone quien lo usa. */
@Component({
  selector: 'simap-icono',
  host: { class: 'inline-block size-5 shrink-0', 'aria-hidden': 'true' },
  template: `
    <svg
      viewBox="0 0 24 24"
      class="size-full"
      fill="none"
      stroke="currentColor"
      stroke-width="1.75"
      stroke-linecap="round"
      stroke-linejoin="round"
    >
      <path [attr.d]="trazo()" />
    </svg>
  `,
})
export class Icono {
  readonly nombre = input.required<NombreIcono>();
  protected readonly trazo = computed(() => TRAZOS[this.nombre()]);
}