import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Credenciales, RespuestaLogin } from './sesion.model';

/** Llamadas de autenticación a simap-core (ADR 0011). */
@Injectable({ providedIn: 'root' })
export class AuthApi {
  private readonly http = inject(HttpClient);

  ingresar(credenciales: Credenciales): Observable<RespuestaLogin> {
    return this.http.post<RespuestaLogin>(`${environment.authUrl}/login`, credenciales);
  }
}
