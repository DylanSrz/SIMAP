import { HttpInterceptorFn } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { finalize } from 'rxjs';
import { SIN_INDICADOR } from './contexto-http';

/** Cuenta las peticiones en curso para la barra de carga global. */
@Injectable({ providedIn: 'root' })
export class CargaStore {
  private readonly enCurso = signal(0);
  readonly activa = computed(() => this.enCurso() > 0);

  iniciar(): void {
    this.enCurso.update((n) => n + 1);
  }

  terminar(): void {
    this.enCurso.update((n) => n - 1);
  }
}

export const cargaInterceptor: HttpInterceptorFn = (peticion, siguiente) => {
  if (peticion.context.get(SIN_INDICADOR)) {
    return siguiente(peticion);
  }
  const carga = inject(CargaStore);
  carga.iniciar();
  return siguiente(peticion).pipe(finalize(() => carga.terminar()));
};
