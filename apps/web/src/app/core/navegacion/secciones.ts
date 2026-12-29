import { Permiso } from '../auth/permisos';
import { NombreIcono } from '../../shared/ui/icono';

export interface Seccion {
  readonly ruta: string;
  readonly etiqueta: string;
  readonly icono: NombreIcono;
  /** Basta con tener uno. Lo usan el menú y el guard de la ruta. */
  readonly permisos: readonly Permiso[];
}

/**
 * Secciones de la aplicación, en el orden del menú. La primera que el usuario
 * puede ver es su página de inicio.
 */
export const SECCIONES = [
  { ruta: 'dashboard', etiqueta: 'Dashboard', icono: 'tablero', permisos: ['DASHBOARD_VER'] },
  {
    ruta: 'ordenes',
    etiqueta: 'Órdenes',
    icono: 'orden',
    permisos: ['ORDEN_CREAR', 'ORDEN_EJECUTAR', 'ORDEN_APROBAR'],
  },
  {
    ruta: 'reportes',
    etiqueta: 'Reportes de anomalías',
    icono: 'alerta',
    permisos: ['ANOMALIA_REPORTAR', 'ANOMALIA_REVISAR'],
  },
  { ruta: 'motores', etiqueta: 'Motores', icono: 'motor', permisos: ['MAQUINA_VER'] },
  { ruta: 'areas', etiqueta: 'Áreas', icono: 'area', permisos: ['AREA_GESTIONAR'] },
  {
    ruta: 'documentos',
    etiqueta: 'Documentos técnicos',
    icono: 'documento',
    permisos: ['DOCUMENTO_GESTIONAR'],
  },
  { ruta: 'usuarios', etiqueta: 'Usuarios', icono: 'usuarios', permisos: ['USUARIO_GESTIONAR'] },
  { ruta: 'roles', etiqueta: 'Roles y permisos', icono: 'escudo', permisos: ['ROL_GESTIONAR'] },
  { ruta: 'auditoria', etiqueta: 'Auditoría', icono: 'historial', permisos: ['AUDITORIA_VER'] },
] as const satisfies readonly Seccion[];