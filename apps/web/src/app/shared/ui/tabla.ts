import { NgTemplateOutlet } from '@angular/common';
import {
  Component,
  Directive,
  TemplateRef,
  computed,
  contentChildren,
  inject,
  input,
  output,
} from '@angular/core';
import { EstadoCarga, EstadoError, EstadoVacio } from './estados';

export interface Columna<T> {
  /** Identifica la columna. Debe ser único en la tabla. */
  readonly clave: string;
  readonly titulo: string;
  readonly numerica?: boolean;
  /** Texto de la celda. No hace falta si la columna tiene su `simapCelda`. */
  readonly valor?: (fila: T) => string | number | null;
}

/**
 * Celda con contenido propio. `de` recibe las filas solo para que `fila` tenga tipo:
 * `<ng-container *simapCelda="'estado'; de: ordenes(); let fila">…</ng-container>`
 */
@Directive({ selector: '[simapCelda]' })
export class Celda<T> {
  readonly clave = input.required<string>({ alias: 'simapCelda' });
  readonly de = input.required<readonly T[]>({ alias: 'simapCeldaDe' });
  readonly plantilla = inject<TemplateRef<{ $implicit: T }>>(TemplateRef);

  static ngTemplateContextGuard<T>(
    _celda: Celda<T>,
    contexto: unknown,
  ): contexto is { $implicit: T } {
    return true;
  }
}

/** Tabla de datos con sus estados de carga, vacío y error. */
@Component({
  selector: 'simap-tabla',
  imports: [EstadoCarga, EstadoError, EstadoVacio, NgTemplateOutlet],
  host: { class: 'block overflow-hidden rounded-xl border border-neutro/30 bg-blanco' },
  template: `
    @if (cargando()) {
      <simap-estado-carga />
    } @else if (error(); as mensaje) {
      <simap-estado-error [mensaje]="mensaje" (reintentar)="reintentar.emit()" />
    } @else if (filas().length === 0) {
      <simap-estado-vacio [titulo]="mensajeVacio()" />
    } @else {
      <!-- En pantallas angostas se desplaza la tabla, no la página. -->
      <div class="overflow-x-auto" role="region" tabindex="0" [attr.aria-label]="descripcion()">
        <table class="w-full border-collapse text-sm">
          <caption class="sr-only">
            {{
              descripcion()
            }}
          </caption>
          <thead class="bg-noche/5">
            <tr>
              @for (columna of columnas(); track columna.clave) {
                <th
                  scope="col"
                  class="px-4 py-3 font-semibold whitespace-nowrap"
                  [class]="columna.numerica ? 'text-right' : 'text-left'"
                >
                  {{ columna.titulo }}
                </th>
              }
            </tr>
          </thead>
          <tbody>
            @for (fila of filas(); track clave()(fila)) {
              <tr class="border-t border-neutro/20 hover:bg-primario/5">
                @for (columna of columnas(); track columna.clave) {
                  <td
                    class="px-4 py-3"
                    [class]="columna.numerica ? 'text-right tabular-nums' : 'text-left'"
                  >
                    @if (plantillas().get(columna.clave); as plantilla) {
                      <ng-container
                        [ngTemplateOutlet]="plantilla"
                        [ngTemplateOutletContext]="{ $implicit: fila }"
                      />
                    } @else {
                      {{ columna.valor?.(fila) ?? '—' }}
                    }
                  </td>
                }
              </tr>
            }
          </tbody>
        </table>
      </div>
    }
  `,
})
export class Tabla<T> {
  readonly filas = input.required<readonly T[]>();
  readonly columnas = input.required<readonly Columna<T>[]>();
  /** Identificador estable de cada fila, por ejemplo su id. */
  readonly clave = input.required<(fila: T) => string | number>();
  /** Qué contiene la tabla, para lectores de pantalla. */
  readonly descripcion = input.required<string>();
  readonly cargando = input(false);
  readonly error = input<string | null>(null);
  readonly mensajeVacio = input('Todavía no hay registros.');
  readonly reintentar = output<void>();

  private readonly celdas = contentChildren<Celda<T>>(Celda);
  protected readonly plantillas = computed(
    () => new Map(this.celdas().map((celda) => [celda.clave(), celda.plantilla])),
  );
}
