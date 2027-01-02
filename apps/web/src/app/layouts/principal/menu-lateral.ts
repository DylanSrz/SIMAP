import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { SesionService } from '../../core/auth/sesion.service';
import { SesionStore } from '../../core/auth/sesion.store';
import { SECCIONES, Seccion } from '../../core/navegacion/secciones';
import { Icono } from '../../shared/ui/icono';

/** Navegación por grupos, solo con las secciones que permiten los permisos del usuario. */
@Component({
  selector: 'simap-menu-lateral',
  imports: [Icono, RouterLink, RouterLinkActive],
  host: { class: 'flex min-h-0 flex-1 flex-col' },
  template: `
    <nav aria-label="Principal" class="flex flex-1 flex-col gap-4 overflow-y-auto px-3 py-3">
      @for (grupo of grupos(); track grupo.nombre) {
        <section [attr.aria-label]="grupo.nombre">
          @if (!contraido()) {
            <p
              class="px-3 pb-1 text-[0.625rem] font-semibold tracking-wider text-texto-suave uppercase"
              aria-hidden="true"
            >
              {{ grupo.nombre }}
            </p>
          }
          <ul class="flex flex-col gap-0.5">
            @for (seccion of grupo.secciones; track seccion.ruta) {
              <li>
                <a
                  [routerLink]="['/', seccion.ruta]"
                  routerLinkActive="bg-primario/10 text-primario [&>simap-icono]:text-primario"
                  ariaCurrentWhenActive="page"
                  class="flex min-h-11 items-center gap-3 rounded-xl px-3 text-[0.8125rem] font-medium transition-colors not-aria-[current=page]:text-texto not-aria-[current=page]:hover:bg-neutro/10 lg:min-h-10"
                  [class.justify-center]="contraido()"
                  [attr.title]="contraido() ? seccion.etiqueta : null"
                  (click)="navegar.emit()"
                >
                  <simap-icono [nombre]="seccion.icono" class="text-texto-suave" />
                  <span [class.sr-only]="contraido()">{{ seccion.etiqueta }}</span>
                </a>
              </li>
            }
          </ul>
        </section>
      }
    </nav>

    <!-- Aquí va el perfil del usuario cuando simap-core entregue su nombre y su rol. -->
    <div class="border-t border-borde p-3">
      <button
        type="button"
        class="flex min-h-11 w-full items-center gap-3 rounded-xl px-3 text-[0.8125rem] font-medium text-texto transition-colors hover:bg-neutro/10"
        [class.justify-center]="contraido()"
        [attr.title]="contraido() ? 'Cerrar sesión' : null"
        (click)="sesion.cerrar()"
      >
        <simap-icono nombre="salir" class="text-texto-suave" />
        <span [class.sr-only]="contraido()">Cerrar sesión</span>
      </button>
    </div>
  `,
})
export class MenuLateral {
  /** Muestra solo los iconos. */
  readonly contraido = input(false);
  readonly navegar = output<void>();

  protected readonly sesion = inject(SesionService);
  private readonly store = inject(SesionStore);

  protected readonly grupos = computed(() => {
    const grupos = new Map<string, Seccion[]>();
    for (const seccion of SECCIONES) {
      if (this.store.tieneAlguno(seccion.permisos)) {
        grupos.set(seccion.grupo, [...(grupos.get(seccion.grupo) ?? []), seccion]);
      }
    }
    return [...grupos].map(([nombre, secciones]) => ({ nombre, secciones }));
  });
}
