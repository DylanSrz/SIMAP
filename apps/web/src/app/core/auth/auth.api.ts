import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { SIN_TOKEN } from '../http/contexto-http';
import { Sesion } from './sesion.model';

/**
 * Llamadas de autenticación a simap-core.
 *
 * CONTRATO PROPUESTO: simap-core aún no expone estas rutas. Cuando se acuerden,
 * solo cambia este archivo.
 */
@Injectable({ providedIn: 'root' })
export class AuthApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.apiUrl}/auth`;

  /** El navegador envía solo la cookie HttpOnly con el token de renovación. */
  renovar(): Observable<Sesion> {
    return this.http.post<Sesion>(`${this.url}/renovar`, null, this.sinToken());
  }

  cerrar(): Observable<void> {
    return this.http.post<void>(`${this.url}/cerrar-sesion`, null, this.sinToken());
  }

  private sinToken() {
    return { context: new HttpContext().set(SIN_TOKEN, true) };
  }
}