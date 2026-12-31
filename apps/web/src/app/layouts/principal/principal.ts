import { DOCUMENT } from '@angular/common';
import { Component, DestroyRef, ElementRef, inject, viewChild } from '@angular/core';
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
      class="sr-only z-20 rounded-lg bg-blanco px-4 py-3 font-semibold focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      (click)="contenido.focus()"
    >
      Saltar al contenido
    </button>

    @if (carga.activa()) {
      <div class="fixed inset-x-0 top-0 z-10 h-1 overflow-hidden bg-primario/20" aria-hidden="true">
        <div class="h-full w-full animate-pulse bg-primario"></div>
      </div>
    }

    <div class="min-h-dvh lg:grid lg:grid-cols-[16rem_minmax(0,1fr)]">
      <aside class="sticky top-0 hidden h-dvh overflow-y-auto bg-noche p-4 lg:block">
        <p class="mb-6 px-3 pt-2 text-2xl font-bold tracking-wide text-blanco">SIMAP</p>
        <simap-menu-lateral />
      </aside>

      <div class="flex min-h-dvh min-w-0 flex-col">
        <simap-encabezado (abrirMenu)="menuMovil.showModal()" />
        <main #contenido tabindex="-1" class="flex-1 bg-neutro/5 p-4 outline-none lg:p-8">
          <router-outlet />
        </main>
      </div>
    </div>

    <dialog
      #menuMovil
      aria-label="Menú"
      class="m-0 h-dvh max-h-none w-72 max-w-[85vw] overflow-y-auto bg-noche p-4 text-blanco backdrop:bg-carbon/60"
      (click)="$event.target === menuMovil && menuMovil.close()"
    >
      <div class="mb-4 flex items-center justify-between pl-3">
        <p class="text-2xl font-bold tracking-wide">SIMAP</p>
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
    </dialog>
  `,
})
export class Principal {
  protected readonly carga = inject(CargaStore);
  protected readonly menuMovil = viewChild.required<ElementRef<HTMLDialogElement>>('menuMovil');

  constructor() {
    // Al girar una tablet puede aparecer el menú fijo: el desplegable ya no hace falta.
    const escritorio = inject(DOCUMENT).defaultView?.matchMedia?.('(min-width: 64rem)');
    const cerrar = () => this.menuMovil().nativeElement.close();
    escritorio?.addEventListener('change', cerrar);
    inject(DestroyRef).onDestroy(() => escritorio?.removeEventListener('change', cerrar));
  }
}