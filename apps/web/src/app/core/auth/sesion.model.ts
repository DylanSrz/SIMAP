import { Permiso } from './permisos';

export interface UsuarioSesion {
  readonly id: number;
  readonly nombreCompleto: string;
  /** Solo para mostrarlo. El acceso se decide siempre con `permisos`. */
  readonly rol: string;
  readonly permisos: readonly Permiso[];
}

export interface Sesion {
  readonly tokenAcceso: string;
  readonly usuario: UsuarioSesion;
}