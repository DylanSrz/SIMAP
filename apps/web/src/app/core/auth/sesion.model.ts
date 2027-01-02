import { Permiso } from './permisos';

export interface Credenciales {
  readonly correo: string;
  readonly contrasena: string;
}

/** Respuesta de `POST /api/auth/login` (ADR 0011). */
export interface RespuestaLogin {
  readonly token: string;
  readonly tipoToken: 'Bearer';
  /** Instante ISO-8601 en que vence el token. */
  readonly expiraEn: string;
}

export interface Sesion {
  readonly token: string;
  readonly permisos: readonly Permiso[];
}
