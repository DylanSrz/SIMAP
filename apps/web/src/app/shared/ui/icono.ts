import { Component, computed, input } from '@angular/core';

/** Trazos en una cuadrícula de 24 × 24. */
const TRAZOS = {
  alerta: 'M12 4 2.5 20h19zM12 10v4M12 17v.01',
  area: 'M12 21c4-4.4 7-7.6 7-11a7 7 0 1 0-14 0c0 3.4 3 6.6 7 11M12 12.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5',
  calendario: 'M4 6h16v14H4zM4 10h16M8 3v4M16 3v4',
  campana: 'M6 16v-5a6 6 0 1 1 12 0v5l1.5 2h-15zM10 21h4',
  cerrar: 'm6 6 12 12M18 6 6 18',
  contraer: 'm11 7-5 5 5 5M18 7l-5 5 5 5',
  escudo: 'm12 3 8 3v6c0 4.5-3.3 7.8-8 9-4.7-1.2-8-4.5-8-9V6zM9 12l2 2 4-4',
  exito: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18M8 12l3 3 5-6',
  historial: 'M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5M12 7v5l3 2',
  info: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18M12 11v5M12 8v.01',
  libro: 'M6 3h13v18H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2M4 17.5h15M8.5 7.5h6',
  llave:
    'M20.4 7.2a5 5 0 0 1-6.7 5.7L7 19.6A1.8 1.8 0 0 1 4.4 17l6.7-6.7a5 5 0 0 1 5.7-6.7l-3 3 .6 3 3 .6z',
  maquina: 'm12 3 7.8 4.5v9L12 21l-7.8-4.5v-9zM12 15.5a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7',
  menu: 'M4 6h16M4 12h16M4 18h16',
  robot: 'M5 9h14v11H5zM12 9V5M10.5 5h3M2 13v3M22 13v3M9 13v1M15 13v1M9.5 17h5',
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
