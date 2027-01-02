import { EstadoNotificacion } from './estado-notificacion';

export class NotificacionInvalidaError extends Error {
  constructor(mensaje: string) {
    super(mensaje);
    this.name = 'NotificacionInvalidaError';
  }
}

export class TransicionInvalidaError extends Error {
  constructor(actual: EstadoNotificacion, nuevo: EstadoNotificacion) {
    super(`Una notificación ${actual} no puede pasar a ${nuevo}`);
    this.name = 'TransicionInvalidaError';
  }
}
