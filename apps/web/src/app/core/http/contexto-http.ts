import { HttpContextToken } from '@angular/common/http';

/** Marca las peticiones que no llevan JWT ni intentan renovar la sesión. */
export const SIN_TOKEN = new HttpContextToken<boolean>(() => false);

/** Marca las peticiones de fondo que no deben mostrar la barra de carga. */
export const SIN_INDICADOR = new HttpContextToken<boolean>(() => false);