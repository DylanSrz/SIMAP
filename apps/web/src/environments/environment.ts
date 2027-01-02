/**
 * Configuración pública: termina en el navegador, así que nunca lleva secretos.
 * Las rutas son relativas para que la API comparta dominio con la web (ver docs/arquitectura.md).
 */
export const environment = {
  apiUrl: '/api/v1',
  authUrl: '/api/auth',
};
