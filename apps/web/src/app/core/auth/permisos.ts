/** Catálogo fijo de permisos. Fuente: tabla `permiso` en docs/datos/schema.sql. */
export const PERMISOS = [
  'USUARIO_GESTIONAR',
  'ROL_GESTIONAR',
  'AREA_GESTIONAR',
  'MAQUINA_GESTIONAR',
  'DOCUMENTO_GESTIONAR',
  'ORDEN_CREAR',
  'ORDEN_EJECUTAR',
  'ORDEN_APROBAR',
  'ANOMALIA_REPORTAR',
  'ANOMALIA_REVISAR',
  'MAQUINA_VER',
  'ASISTENTE_USAR',
  'DASHBOARD_VER',
  'AUDITORIA_VER',
] as const;

export type Permiso = (typeof PERMISOS)[number];
