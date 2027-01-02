import { Permiso } from './permisos';

/**
 * Lee los códigos de permiso que trae el JWT (ADR 0010). No comprueba la firma:
 * eso lo hace simap-core en cada petición. Aquí solo sirven para mostrar u ocultar.
 */
export function permisosDelToken(token: string): readonly Permiso[] {
  const contenido = token.split('.')[1] ?? '';
  const datos: unknown = JSON.parse(atob(contenido.replace(/-/g, '+').replace(/_/g, '/')));
  const permisos = (datos as { permisos?: unknown } | null)?.permisos;
  if (!Array.isArray(permisos)) {
    throw new Error('El token no trae la lista de permisos');
  }
  return permisos;
}
