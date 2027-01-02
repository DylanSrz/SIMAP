import { Component, booleanAttribute, computed, input } from '@angular/core';

const BASE =
  'relative inline-flex min-h-11 items-center justify-center gap-2 rounded-lg px-4 py-2 ' +
  'text-sm font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-60';

const VARIANTES = {
  primario: 'bg-primario text-blanco enabled:hover:bg-primario-oscuro',
  secundario: 'border border-neutro/50 bg-blanco text-carbon enabled:hover:bg-neutro/10',
  peligro: 'bg-alerta text-blanco enabled:hover:bg-alerta/90',
  texto: 'text-primario-oscuro enabled:hover:bg-primario/10',
} as const;

export type VarianteBoton = keyof typeof VARIANTES;

/**
 * Se aplica sobre un <button> nativo para conservar teclado y formularios:
 * `<button simapBoton type="submit" [cargando]="guardando()">Guardar</button>`
 */
@Component({
  selector: 'button[simapBoton]',
  host: {
    '[class]': 'clases()',
    '[disabled]': 'disabled() || cargando()',
    '[attr.aria-busy]': 'cargando() || null',
  },
  template: `
    @if (cargando()) {
      <span
        class="size-4 animate-spin rounded-full border-2 border-current border-r-transparent"
        aria-hidden="true"
      ></span>
    }
    <ng-content />
  `,
})
export class Boton {
  readonly variante = input<VarianteBoton>('primario');
  /** Bloquea el botón mientras termina la acción, para no enviarla dos veces. */
  readonly cargando = input(false, { transform: booleanAttribute });
  readonly disabled = input(false, { transform: booleanAttribute });

  protected readonly clases = computed(() => `${BASE} ${VARIANTES[this.variante()]}`);
}
