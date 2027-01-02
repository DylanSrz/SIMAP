import { ValidationErrors } from '@angular/forms';

type CrearMensaje = (detalle: Record<string, unknown>) => string;

const MENSAJES: Readonly<Record<string, CrearMensaje>> = {
  required: () => 'Este dato es obligatorio.',
  email: () => 'Escribe un correo válido, por ejemplo nombre@planta.com.',
  minlength: (d) => `Escribe al menos ${d['requiredLength']} caracteres.`,
  maxlength: (d) => `Escribe como máximo ${d['requiredLength']} caracteres.`,
  min: (d) => `El valor mínimo es ${d['min']}.`,
  max: (d) => `El valor máximo es ${d['max']}.`,
};

/**
 * Mensaje del primer error. Un validador propio, o un error del servidor, puede
 * traer su texto: `control.setErrors({ servidor: 'Ese código ya existe.' })`.
 */
export function mensajeDeError(errores: ValidationErrors | null): string | null {
  const primero = Object.entries(errores ?? {})[0];
  if (!primero) {
    return null;
  }
  const [clave, detalle] = primero;
  if (typeof detalle === 'string') {
    return detalle;
  }
  return MENSAJES[clave]?.(detalle) ?? 'Este dato no es válido.';
}
