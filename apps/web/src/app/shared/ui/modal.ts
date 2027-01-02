import { Component, ElementRef, afterRenderEffect, input, model, viewChild } from '@angular/core';
import { Icono } from './icono';

let siguienteId = 0;

/**
 * Ventana modal sobre <dialog>: el navegador retiene el foco, bloquea el fondo
 * y devuelve el foco al cerrar. Los botones van en un elemento con el atributo `pie`.
 */
@Component({
  selector: 'simap-modal',
  imports: [Icono],
  template: `
    <dialog
      #dialogo
      class="m-auto max-h-[90dvh] w-[calc(100%-2rem)] max-w-lg rounded-xl bg-blanco p-0 text-carbon shadow-xl backdrop:bg-carbon/60"
      [attr.aria-labelledby]="id"
      (close)="abierto.set(false)"
      (cancel)="alCancelar($event)"
    >
      <header class="flex items-start justify-between gap-4 p-5 pb-3">
        <h2 [id]="id" class="text-lg font-semibold">{{ titulo() }}</h2>
        @if (descartable()) {
          <button
            type="button"
            class="-m-2.5 grid size-11 shrink-0 place-items-center rounded-lg"
            aria-label="Cerrar"
            (click)="abierto.set(false)"
          >
            <simap-icono nombre="cerrar" />
          </button>
        }
      </header>
      <div class="px-5 pb-5"><ng-content /></div>
      <footer class="flex flex-wrap justify-end gap-3 px-5 pb-5 empty:hidden">
        <ng-content select="[pie]" />
      </footer>
    </dialog>
  `,
})
export class Modal {
  readonly titulo = input.required<string>();
  readonly abierto = model(false);
  /** En falso, solo se cierra con los botones del pie. */
  readonly descartable = input(true);

  protected readonly id = `simap-modal-${siguienteId++}`;
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');

  constructor() {
    afterRenderEffect(() => {
      const dialogo = this.dialogo().nativeElement;
      if (this.abierto() && !dialogo.open) {
        dialogo.showModal();
      } else if (!this.abierto() && dialogo.open) {
        dialogo.close();
      }
    });
  }

  protected alCancelar(evento: Event): void {
    if (!this.descartable()) {
      evento.preventDefault();
    }
  }
}
