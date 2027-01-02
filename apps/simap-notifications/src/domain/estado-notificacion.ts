export enum EstadoNotificacion {
  PENDIENTE = 'PENDIENTE',
  ENVIADA = 'ENVIADA',
  FALLIDA = 'FALLIDA',
  DLQ = 'DLQ',
}

const TRANSICIONES: Record<EstadoNotificacion, readonly EstadoNotificacion[]> =
  {
    [EstadoNotificacion.PENDIENTE]: [
      EstadoNotificacion.ENVIADA,
      EstadoNotificacion.FALLIDA,
    ],
    [EstadoNotificacion.FALLIDA]: [
      EstadoNotificacion.ENVIADA,
      EstadoNotificacion.FALLIDA,
      EstadoNotificacion.DLQ,
    ],
    [EstadoNotificacion.ENVIADA]: [],
    [EstadoNotificacion.DLQ]: [],
  };

export function puedePasarA(
  actual: EstadoNotificacion,
  nuevo: EstadoNotificacion,
): boolean {
  return TRANSICIONES[actual].includes(nuevo);
}
