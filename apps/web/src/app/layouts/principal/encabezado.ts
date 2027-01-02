import { Component, computed, inject, output } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter, map } from 'rxjs';
import { SesionStore } from '../../core/auth/sesion.store';
import { SECCIONES } from '../../core/navegacion/secciones';
import { Icono } from '../../shared/ui/icono';

/** Barra superior: título de la sección actual y accesos rápidos. */
@Component({
  selector: 'simap-encabezado',
  imports: [Icono, RouterLink],
  host: { class: 'sticky top-0 z-10 block' },
  template: `
    <header
      class="flex min-h-20 items-center gap-3 border-b border-borde bg-blanco px-4 py-3 shadow-sm shadow-noche/5 lg:px-6"
    >
      <button
        type="button"
        class="-ml-2 grid size-11 shrink-0 place-items-center rounded-lg text-texto lg:hidden"
        aria-label="Abrir menú"
        aria-haspopup="dialog"
        (click)="abrirMenu.emit()"
      >
        <simap-icono nombre="menu" class="size-6" />
      </button>

      <div class="min-w-0 flex-1">
        @if (seccion(); as seccion) {
          <h1 class="truncate text-lg font-semibold text-noche lg:text-2xl">
            {{ seccion.etiqueta }}
          </h1>
          <p class="truncate text-xs font-medium text-texto-suave">{{ seccion.grupo }}</p>
        }
      </div>

      @if (store.tieneAlguno(['ASISTENTE_USAR'])) {
        <a
          routerLink="/asistente"
          aria-label="Asistente IA"
          class="grid size-11 shrink-0 place-items-center rounded-[0.625rem] border border-primario/20 bg-primario/10 text-primario transition-colors hover:bg-primario/20"
        >
          <simap-icono nombre="robot" />
        </a>
      }
      <a
        routerLink="/notificaciones"
        aria-label="Notificaciones"
        class="grid size-11 shrink-0 place-items-center rounded-[0.625rem] border border-borde bg-blanco text-texto-suave transition-colors hover:bg-neutro/10"
      >
        <simap-icono nombre="campana" />
      </a>
    </header>
  `,
})
export class Encabezado {
  readonly abrirMenu = output<void>();
  protected readonly store = inject(SesionStore);
  private readonly router = inject(Router);

  private readonly url = toSignal(
    this.router.events.pipe(
      filter((evento) => evento instanceof NavigationEnd),
      map((evento) => evento.urlAfterRedirects),
    ),
    { initialValue: this.router.url },
  );

  protected readonly seccion = computed(() => {
    const ruta = this.url().split(/[/?#]/)[1];
    return SECCIONES.find((seccion) => seccion.ruta === ruta);
  });
}
