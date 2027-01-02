import { Permiso } from '../auth/permisos';
import { NombreIcono } from '../../shared/ui/icono';

export interface Seccion {
  readonly ruta: string;
  readonly etiqueta: string;
  readonly grupo: string;
  readonly icono: NombreIcono;
  /** Basta con tener uno. Vacío: la ve cualquiera con sesión. Lo usan el menú y el guard. */
  readonly permisos: readonly Permiso[];
}

const ORDENES = ['ORDEN_CREAR', 'ORDEN_EJECUTAR', 'ORDEN_APROBAR'] as const;

/** Secciones de la aplicación, en el orden y los grupos del menú de Figma. */
export const SECCIONES = [
  {
    ruta: 'asistente',
    etiqueta: 'Asistente IA',
    grupo: 'Inteligencia artificial',
    icono: 'robot',
    permisos: ['ASISTENTE_USAR'],
  },
  {
    ruta: 'panel',
    etiqueta: 'Panel principal',
    grupo: 'General',
    icono: 'tablero',
    permisos: ['DASHBOARD_VER'],
  },
  {
    ruta: 'maquinas',
    etiqueta: 'Máquinas',
    grupo: 'Operaciones',
    icono: 'maquina',
    permisos: ['MAQUINA_VER'],
  },
  {
    ruta: 'mantenimientos',
    etiqueta: 'Mantenimientos',
    grupo: 'Operaciones',
    icono: 'llave',
    permisos: ORDENES,
  },
  {
    ruta: 'reportes',
    etiqueta: 'Reportes e incidentes',
    grupo: 'Operaciones',
    icono: 'alerta',
    permisos: ['ANOMALIA_REPORTAR', 'ANOMALIA_REVISAR'],
  },
  {
    ruta: 'calendario',
    etiqueta: 'Calendario',
    grupo: 'Operaciones',
    icono: 'calendario',
    permisos: ORDENES,
  },
  {
    ruta: 'manuales',
    etiqueta: 'Manuales y documentación',
    grupo: 'Recursos',
    icono: 'libro',
    permisos: ['MAQUINA_VER', 'DOCUMENTO_GESTIONAR'],
  },
  {
    ruta: 'notificaciones',
    etiqueta: 'Notificaciones',
    grupo: 'Comunicación',
    icono: 'campana',
    permisos: [],
  },
  {
    ruta: 'usuarios',
    etiqueta: 'Usuarios',
    grupo: 'Administración',
    icono: 'usuarios',
    permisos: ['USUARIO_GESTIONAR'],
  },
  {
    ruta: 'roles',
    etiqueta: 'Roles y permisos',
    grupo: 'Administración',
    icono: 'escudo',
    permisos: ['ROL_GESTIONAR'],
  },
  {
    ruta: 'areas',
    etiqueta: 'Áreas',
    grupo: 'Administración',
    icono: 'area',
    permisos: ['AREA_GESTIONAR'],
  },
  {
    ruta: 'auditoria',
    etiqueta: 'Auditoría',
    grupo: 'Administración',
    icono: 'historial',
    permisos: ['AUDITORIA_VER'],
  },
] as const satisfies readonly Seccion[];
