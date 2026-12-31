import { Component, computed, inject, output } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { SesionStore } from '../../core/auth/sesion.store';
import { SECCIONES } from '../../core/navegacion/secciones';
import { Icono } from '../../shared/ui/icono';

/** Menú con las secciones que el usuario puede ver según sus permisos. */
@Component({
  selector: 'simap-menu-lateral',
  imports: [Icono, RouterLink, RouterLinkActive],
  host: { class: 'block' },
  template: `
    <nav aria-label="Principal">
      <ul class="flex flex-col gap-1">
        @for (seccion of secciones(); track seccion.ruta) {
          <li>
            <a
              [routerLink]="['/', seccion.ruta]"
              routerLinkActive="bg-primario font-semibold"
              ariaCurrentWhenActive="page"
              class="flex min-h-11 items-center gap-3 rounded-lg px-3 text-sm text-blanco transition-colors not-aria-[current=page]:hover:bg-blanco/10"
              (click)="navegar.emit()"
            >
              <simap-icono [nombre]="seccion.icono" />
              {{ seccion.etiqueta }}
            </a>
          </li>
        }
      </ul>
    </nav>
  `,
})
export class MenuLateral {
  private readonly sesion = inject(SesionStore);
  readonly navegar = output<void>();

  protected readonly secciones = computed(() =>
    SECCIONES.filter((seccion) => this.sesion.tieneAlguno(seccion.permisos)),
  );
}