import { Injectable, computed, signal } from '@angular/core';
import { Permiso } from './permisos';
import { Sesion } from './sesion.model';

/**
 * Estado de la sesión. El token vive solo en memoria: en localStorage
 * lo podría leer cualquier script inyectado en la página.
 */
@Injectable({ providedIn: 'root' })
export class SesionStore {
  private readonly sesion = signal<Sesion | null>(null);

  readonly usuario = computed(() => this.sesion()?.usuario ?? null);
  readonly token = computed(() => this.sesion()?.tokenAcceso ?? null);
  readonly autenticado = computed(() => this.sesion() !== null);
  private readonly permisos = computed(() => new Set(this.usuario()?.permisos));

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