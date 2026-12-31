import { Component, inject, output } from '@angular/core';
import { SesionService } from '../../core/auth/sesion.service';
import { Icono } from '../../shared/ui/icono';

/** Barra superior. Falta el nombre del usuario: simap-core todavía no lo entrega. */
@Component({
  selector: 'simap-encabezado',
  imports: [Icono],
  host: { class: 'block' },
  template: `
    <header
      class="flex h-16 items-center gap-3 border-b border-neutro/30 bg-blanco px-4 lg:justify-end lg:px-8"
    >
      <button
        type="button"
        class="-ml-2 grid size-11 place-items-center rounded-lg lg:hidden"
        aria-label="Abrir menú"
        aria-haspopup="dialog"
        (click)="abrirMenu.emit()"
      >
        <simap-icono nombre="menu" class="size-6" />
      </button>
      <span class="flex-1 text-lg font-bold tracking-wide text-noche lg:hidden">SIMAP</span>

      <button
        type="button"
        class="-mr-2 flex min-h-11 min-w-11 items-center justify-center gap-2 rounded-lg px-2 text-sm font-medium hover:bg-neutro/10"
        (click)="sesion.cerrar()"
      >
        <simap-icono nombre="salir" />
        <span class="max-sm:sr-only">Cerrar sesión</span>
      </button>
    </header>
  `,
})
export class Encabezado {
  protected readonly sesion = inject(SesionService);
  readonly abrirMenu = output<void>();
}