import { Injectable, computed, signal } from '@angular/core';
import { Permiso } from './permisos';
import { Sesion } from './sesion.model';

/**
 * Estado de la sesión. El token vive solo en memoria: en localStorage lo podría
 * leer cualquier script inyectado en la página. Al recargar hay que ingresar de nuevo.
 */
@Injectable({ providedIn: 'root' })
export class SesionStore {
  private readonly sesion = signal<Sesion | null>(null);

  readonly token = computed(() => this.sesion()?.token ?? null);
  readonly autenticado = computed(() => this.sesion() !== null);
  private readonly permisos = computed(() => new Set(this.sesion()?.permisos));

  establecer(sesion: Sesion): void {
    this.sesion.set(sesion);
  }

  limpiar(): void {
    this.sesion.set(null);
  }

  /** Verdadero si el usuario tiene al menos uno de los permisos. */
  tieneAlguno(permisos: readonly Permiso[]): boolean {
    return permisos.some((permiso) => this.permisos().has(permiso));
  }
}