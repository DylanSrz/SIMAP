import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { CargaStore, cargaInterceptor } from '../http/carga.interceptor';
import { ErrorApi } from '../http/error-api';
import { errorInterceptor } from '../http/error.interceptor';
import { authInterceptor } from './auth.interceptor';
import { Sesion } from './sesion.model';
import { SesionService } from './sesion.service';
import { SesionStore } from './sesion.store';

const RENOVAR = '/api/v1/auth/renovar';
const NO_AUTORIZADO = { status: 401, statusText: 'Unauthorized' };

function sesionCon(tokenAcceso: string): Sesion {
  return { tokenAcceso, usuario: { id: 1, nombreCompleto: 'Ana', rol: 'Técnico', permisos: [] } };
}

describe('authInterceptor', () => {
  let http: HttpClient;
  let servidor: HttpTestingController;
  let store: SesionStore;
  let navegar: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([errorInterceptor, cargaInterceptor, authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    servidor = TestBed.inject(HttpTestingController);
    store = TestBed.inject(SesionStore);
    navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    store.establecer(sesionCon('viejo'));
  });

  afterEach(() => {
    servidor.verify();
    expect(TestBed.inject(CargaStore).activa()).toBe(false);
  });

  it('agrega el JWT a las peticiones de la API', () => {
    http.get('/api/v1/motores').subscribe();
    const { request, flush } = capturar('/api/v1/motores');
    expect(request.headers.get('Authorization')).toBe('Bearer viejo');
    flush([]);
  });

  it('no envía el JWT a otros dominios', () => {
    http.get('https://archivos.example.com/manual.pdf').subscribe();
    const { request, flush } = capturar('https://archivos.example.com/manual.pdf');
    expect(request.headers.has('Authorization')).toBe(false);
    flush(null);
  });

  it('ante un 401 renueva el token y repite la petición', () => {
    const respuesta = vi.fn();
    http.get('/api/v1/motores').subscribe(respuesta);
    servidor.expectOne('/api/v1/motores').flush(null, NO_AUTORIZADO);

    const renovacion = servidor.expectOne(RENOVAR);
    expect(renovacion.request.headers.has('Authorization')).toBe(false);
    renovacion.flush(sesionCon('nuevo'));

    const { request, flush } = capturar('/api/v1/motores');
    expect(request.headers.get('Authorization')).toBe('Bearer nuevo');
    flush(['MOT-001']);
    expect(respuesta).toHaveBeenCalledWith(['MOT-001']);
    expect(navegar).not.toHaveBeenCalled();
  });

  it('comparte una sola renovación entre peticiones simultáneas', () => {
    http.get('/api/v1/a').subscribe();
    http.get('/api/v1/b').subscribe();
    const a = servidor.expectOne('/api/v1/a');
    const b = servidor.expectOne('/api/v1/b');
    a.flush(null, NO_AUTORIZADO);
    b.flush(null, NO_AUTORIZADO);
    servidor.expectOne(RENOVAR).flush(sesionCon('nuevo'));
    servidor.expectOne('/api/v1/a').flush(null);
    servidor.expectOne('/api/v1/b').flush(null);
  });

  it('usa el token ya renovado si el 401 llega tarde', () => {
    http.get('/api/v1/lenta').subscribe();
    const lenta = servidor.expectOne('/api/v1/lenta');
    store.establecer(sesionCon('nuevo'));
    lenta.flush(null, NO_AUTORIZADO);
    const { request, flush } = capturar('/api/v1/lenta');
    expect(request.headers.get('Authorization')).toBe('Bearer nuevo');
    flush(null);
  });

  it('si la renovación da 401, cierra la sesión y lleva al ingreso', () => {
    const error = vi.fn();
    http.get('/api/v1/motores').subscribe({ error });
    servidor.expectOne('/api/v1/motores').flush(null, NO_AUTORIZADO);
    servidor.expectOne(RENOVAR).flush(null, NO_AUTORIZADO);

    expect(store.autenticado()).toBe(false);
    expect(navegar).toHaveBeenCalledWith(['/ingresar'], { queryParams: { volver: '/' } });
    expect(error.mock.calls[0]?.[0]).toBeInstanceOf(ErrorApi);
    expect(error.mock.calls[0]?.[0].estado).toBe(401);
  });

  it('si el servidor falla al renovar, conserva la sesión', () => {
    http.get('/api/v1/motores').subscribe({ error: () => undefined });
    servidor.expectOne('/api/v1/motores').flush(null, NO_AUTORIZADO);
    servidor.expectOne(RENOVAR).flush(null, { status: 503, statusText: 'Unavailable' });
    expect(store.autenticado()).toBe(true);
    expect(navegar).not.toHaveBeenCalled();
  });

  it('repite solo una vez: un segundo 401 cierra la sesión', () => {
    http.get('/api/v1/motores').subscribe({ error: () => undefined });
    servidor.expectOne('/api/v1/motores').flush(null, NO_AUTORIZADO);
    servidor.expectOne(RENOVAR).flush(sesionCon('nuevo'));
    servidor.expectOne('/api/v1/motores').flush(null, NO_AUTORIZADO);
    expect(store.autenticado()).toBe(false);
  });

  it('cerrar sesión descarta una renovación en curso', () => {
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    http.get('/api/v1/motores').subscribe({ error: () => undefined });
    servidor.expectOne('/api/v1/motores').flush(null, NO_AUTORIZADO);
    const renovacion = servidor.expectOne(RENOVAR);
    TestBed.inject(SesionService).cerrar();
    expect(renovacion.cancelled).toBe(true);
    servidor.expectOne('/api/v1/auth/cerrar-sesion').flush(null);
    expect(store.autenticado()).toBe(false);
  });

  function capturar(url: string) {
    const peticion = servidor.expectOne(url);
    return {
      request: peticion.request,
      flush: (cuerpo: string[] | null) => peticion.flush(cuerpo),
    };
  }
});