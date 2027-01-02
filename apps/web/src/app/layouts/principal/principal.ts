import { DOCUMENT } from '@angular/common';
import { Component, DestroyRef, ElementRef, inject, signal, viewChild } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { CargaStore } from '../../core/http/carga.interceptor';
import { Icono } from '../../shared/ui/icono';
import { Encabezado } from './encabezado';
import { MenuLateral } from './menu-lateral';

/** Estructura de las pantallas con sesión: menú fijo en escritorio y desplegable en móvil. */
@Component({
  selector: 'simap-principal',
  imports: [Encabezado, Icono, MenuLateral, RouterOutlet],
  template: `
    <button
      type="button"
      class="sr-only z-30 rounded-lg bg-blanco px-4 py-3 font-semibold focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      (click)="contenido.focus()"
    >
      Saltar al contenido
    </button>

    @if (carga.activa()) {
      <div class="fixed inset-x-0 top-0 z-20 h-1 overflow-hidden bg-primario/20" aria-hidden="true">
        <div class="h-full w-full animate-pulse bg-primario"></div>
      </div>
    }

    <div class="flex min-h-dvh">
      <aside
        class="sticky top-0 hidden h-dvh shrink-0 flex-col border-r border-borde bg-blanco lg:flex"
        [class]="contraido() ? 'w-20' : 'w-70'"
      >
        <div
          class="flex min-h-20 items-center gap-3 border-b border-borde px-4"
          [class.justify-center]="contraido()"
        >
          @if (!contraido()) {
            <img src="logo-simap.svg" alt="" class="size-10 rounded-xl bg-primario/10 p-1.5" />
            <p class="flex-1 text-lg font-bold text-noche">SIMAP</p>
          }
          <button
            type="button"
            class="grid size-8 place-items-center rounded-lg border border-borde bg-neutro/5 text-texto-suave hover:bg-neutro/10"
            [attr.aria-label]="contraido() ? 'Expandir menú' : 'Contraer menú'"
            (click)="contraido.set(!contraido())"
          >
            <simap-icono nombre="contraer" [class.rotate-180]="contraido()" />
          </button>
        </div>
        <simap-menu-lateral [contraido]="contraido()" />
      </aside>

      <div class="flex min-w-0 flex-1 flex-col">
        <simap-encabezado (abrirMenu)="menuMovil.showModal()" />
        <main #contenido tabindex="-1" class="flex-1 bg-primario/[0.03] p-4 outline-none lg:p-6">
          <router-outlet />
        </main>
      </div>
    </div>

    <dialog
      #menuMovil
      aria-label="Menú"
      class="m-0 h-dvh max-h-none w-72 max-w-[85vw] bg-blanco text-texto backdrop:bg-carbon/60"
      (click)="$event.target === menuMovil && menuMovil.close()"
    >
      <div class="flex h-full flex-col">
        <div class="flex min-h-20 items-center gap-3 border-b border-borde px-4">
          <img src="logo-simap.svg" alt="" class="size-10 rounded-xl bg-primario/10 p-1.5" />
          <p class="flex-1 text-lg font-bold text-noche">SIMAP</p>
          <button
            type="button"
            class="grid size-11 place-items-center rounded-lg"
            aria-label="Cerrar menú"
            (click)="menuMovil.close()"
          >
            <simap-icono nombre="cerrar" />
          </button>
        </div>
        <simap-menu-lateral (navegar)="menuMovil.close()" />
      </div>
    </dialog>
  `,
})
export class Principal {
  protected readonly carga = inject(CargaStore);
  protected readonly contraido = signal(false);
  protected readonly menuMovil = viewChild.required<ElementRef<HTMLDialogElement>>('menuMovil');

  constructor() {
    // Al girar una tablet puede aparecer el menú fijo: el desplegable ya no hace falta.
    const escritorio = inject(DOCUMENT).defaultView?.matchMedia?.('(min-width: 64rem)');
    const cerrar = () => this.menuMovil().nativeElement.close();
    escritorio?.addEventListener('change', cerrar);
    inject(DestroyRef).onDestroy(() => escritorio?.removeEventListener('change', cerrar));
  }
}
