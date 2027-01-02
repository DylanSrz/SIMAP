import { Component, computed, input } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { switchMap } from 'rxjs';
import { mensajeDeError } from './mensajes-validacion';

let siguienteId = 0;

/**
 * Campo de texto con etiqueta, ayuda y mensaje de error enlazados.
 * El error aparece al salir del campo o al llamar `form.markAllAsTouched()`.
 * Para números usa `modoTeclado="decimal"`: el valor llega como texto.
 */
@Component({
  selector: 'simap-campo',
  imports: [ReactiveFormsModule],
  host: { class: 'block' },
  template: `
    <label [for]="id" class="mb-1 block text-sm font-medium">
      {{ etiqueta() }}
      @if (obligatorio()) {
        <span class="text-alerta" aria-hidden="true">*</span>
      }
    </label>
    <input
      [id]="id"
      [type]="tipo()"
      [formControl]="control()"
      [attr.inputmode]="modoTeclado()"
      [attr.autocomplete]="autocompletar()"
      [attr.placeholder]="ejemplo()"
      [attr.aria-required]="obligatorio() || null"
      [attr.aria-invalid]="error() ? true : null"
      [attr.aria-describedby]="descripcion()"
      class="block min-h-11 w-full rounded-lg border bg-blanco px-3 py-2 text-base placeholder:text-neutro disabled:bg-neutro/10 disabled:opacity-70"
      [class]="error() ? 'border-alerta' : 'border-neutro/70'"
    />
    @if (error(); as mensaje) {
      <p [id]="id + '-error'" class="mt-1 text-sm text-alerta">{{ mensaje }}</p>
    } @else if (ayuda()) {
      <p [id]="id + '-ayuda'" class="mt-1 text-sm text-neutro">{{ ayuda() }}</p>
    }
  `,
})
export class Campo {
  readonly etiqueta = input.required<string>();
  readonly control = input.required<FormControl<string> | FormControl<string | null>>();
  readonly tipo = input<'text' | 'email' | 'password' | 'tel' | 'search' | 'date'>('text');
  readonly ayuda = input<string>();
  readonly ejemplo = input<string>();
  readonly autocompletar = input<string>();
  readonly modoTeclado = input<'numeric' | 'decimal'>();

  protected readonly id = `simap-campo-${siguienteId++}`;

  /** Los formularios no son signals: cada evento del control vuelve a evaluar el estado. */
  private readonly evento = toSignal(
    toObservable(this.control).pipe(switchMap((control) => control.events)),
  );

  protected readonly error = computed(() => {
    this.evento();
    const control = this.control();
    return control.touched ? mensajeDeError(control.errors) : null;
  });

  protected readonly obligatorio = computed(() => {
    this.evento();
    return this.control().hasValidator(Validators.required);
  });

  protected readonly descripcion = computed(() => {
    if (this.error()) {
      return `${this.id}-error`;
    }
    return this.ayuda() ? `${this.id}-ayuda` : null;
  });
}
