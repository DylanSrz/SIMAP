import { Component, booleanAttribute, computed, input, output } from '@angular/core';
import { Icono, NombreIcono } from './icono';

interface Estilo {
  readonly icono: NombreIcono;
  readonly caja: string;
  readonly color: string;
}

/** El texto va siempre en negro: verde y naranja no contrastan lo suficiente sobre blanco. */
const ESTILOS = {
  info: { icono: 'info', caja: 'border-info/40 bg-info/10', color: 'text-info' },
  exito: { icono: 'exito', caja: 'border-exito/40 bg-exito/10', color: 'text-exito' },
  advertencia: {
    icono: 'alerta',
    caja: 'border-advertencia/60 bg-advertencia/15',
    color: 'text-carbon',
  },
  error: { icono: 'alerta', caja: 'border-alerta/40 bg-alerta/10', color: 'text-alerta' },
} as const satisfies Record<string, Estilo>;

export type TipoAviso = keyof typeof ESTILOS;

@Component({
  selector: 'simap-aviso',
  imports: [Icono],
  host: { class: 'block' },
  template: `
    <div
      class="flex items-start gap-3 rounded-lg border p-4 text-sm text-carbon"
      [class]="estilo().caja"
      [attr.role]="tipo() === 'error' ? 'alert' : 'status'"
    >
      <simap-icono [nombre]="estilo().icono" [class]="estilo().color" />
      <div class="min-w-0 flex-1">
        @if (titulo()) {
          <p class="font-semibold">{{ titulo() }}</p>
        }
        <ng-content />
      </div>
      @if (cerrable()) {
        <button
          type="button"
          class="-m-3 grid size-11 shrink-0 place-items-center rounded-lg"
          aria-label="Cerrar aviso"
          (click)="cerrar.emit()"
        >
          <simap-icono nombre="cerrar" />
        </button>
      }
    </div>
  `,
})
export class Aviso {
  readonly tipo = input<TipoAviso>('info');
  readonly titulo = input<string>();
  readonly cerrable = input(false, { transform: booleanAttribute });
  readonly cerrar = output<void>();

  protected readonly estilo = computed(() => ESTILOS[this.tipo()]);
}
