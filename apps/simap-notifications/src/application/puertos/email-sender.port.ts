export interface Correo {
  destinatario: string;
  asunto: string;
  plantilla: string;
  /** Valores con los que se completa la plantilla. */
  datos: Record<string, unknown>;
}

export abstract class EmailSenderPort {
  /**
   * Envía el correo y devuelve el identificador que le da el proveedor, si lo
   * hay. Lanza un error si no se pudo enviar.
   */
  abstract enviar(correo: Correo): Promise<string | null>;
}
