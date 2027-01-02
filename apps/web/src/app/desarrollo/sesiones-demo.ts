import { PERMISOS, Permiso } from '../core/auth/permisos';

export interface RolDemo {
  readonly nombre: string;
  readonly permisos: readonly Permiso[];
}

/** Permisos por defecto de docs/datos/schema.sql, solo para `npm start`. */
export const ROLES_DEMO: readonly RolDemo[] = [
  {
    nombre: 'Administrador',
    permisos: PERMISOS.filter(
      (permiso) => !['ORDEN_EJECUTAR', 'ORDEN_APROBAR', 'ASISTENTE_USAR'].includes(permiso),
    ),
  },
  {
    nombre: 'Supervisor',
    permisos: [
      'MAQUINA_GESTIONAR',
      'DOCUMENTO_GESTIONAR',
      'ORDEN_CREAR',
      'ORDEN_APROBAR',
      'ANOMALIA_REPORTAR',
      'ANOMALIA_REVISAR',
      'MAQUINA_VER',
      'ASISTENTE_USAR',
      'DASHBOARD_VER',
    ],
  },
  {
    nombre: 'Técnico',
    permisos: ['ORDEN_EJECUTAR', 'ANOMALIA_REPORTAR', 'MAQUINA_VER', 'ASISTENTE_USAR'],
  },
  {
    nombre: 'Operador',
    permisos: ['ANOMALIA_REPORTAR', 'MAQUINA_VER', 'ASISTENTE_USAR', 'DASHBOARD_VER'],
  },
];
