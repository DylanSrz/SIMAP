import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { CargaStore, cargaInterceptor } from '../http/carga.interceptor';
import { ErrorApi } from '../http/error-api';
import { errorInterceptor } from '../http/error.interceptor';
import { authInterceptor } from './auth.interceptor';
import { SesionService } from './sesion.service';
import { SesionStore } from './sesion.store';

const LOGIN = '/api/auth/login';
const CREDENCIALES = { correo: 'ana@planta.com', contrasena: 'clave-de-prueba' };
const NO_AUTORIZADO = { status: 401, statusText: 'Unauthorized' };

/** Un JWT sin firma válida: el frontend solo lee su contenido. */
function tokenCon(contenido: object): string {
  const base64 = btoa(JSON.stringify(contenido));
  return `e30.${base64.replace(/\+/g, '-').replace(/\//g, '_').replace(/=/g, '')}.firma`;
}

describe('sesión e interceptores', () => {
  let http: HttpClient;
  let servidor: HttpTestingController;
  let store: SesionStore;
  let sesion: SesionService;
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
    sesion = TestBed.inject(SesionService);
    navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  });

  afterEach(() => {
    servidor.verify();
    expect(TestBed.inject(CargaStore).activa()).toBe(false);
  });

  it('al ingresar guarda el token y lee los permisos del JWT', () => {
    const token = tokenCon({ sub: '7', permisos: ['MAQUINA_VER', 'ORDEN_CREAR'] });
    sesion.ingresar(CREDENCIALES).subscribe();

    const { request, flush } = capturar(LOGIN);
    expect(request.body).toEqual(CREDENCIALES);
    flush({ token, tipoToken: 'Bearer', expiraEn: '2026-12-31T23:15:00Z' });

    expect(store.token()).toBe(token);
    expect(store.tieneAlguno(['ORDEN_CREAR'])).toBe(true);
    expect(store.tieneAlguno(['ROL_GESTIONAR'])).toBe(false);
  });

  it('con credenciales incorrectas muestra el mensaje del servidor y no navega', () => {
    const error = vi.fn();
    sesion.ingresar(CREDENCIALES).subscribe({ error });
    servidor.expectOne(LOGIN).flush({ mensaje: 'Correo o contraseña incorrectos' }, NO_AUTORIZADO);

    expect(error.mock.calls[0]?.[0]).toBeInstanceOf(ErrorApi);
    expect(error.mock.calls[0]?.[0].message).toBe('Correo o contraseña incorrectos');
    expect(store.autenticado()).toBe(false);
    expect(navegar).not.toHaveBeenCalled();
  });

  it('no abre la sesión si el token no trae permisos', () => {
    const error = vi.fn();
    sesion.ingresar(CREDENCIALES).subscribe({ error });
    capturar(LOGIN).flush({ token: tokenCon({ sub: '7' }) });
    expect(error).toHaveBeenCalled();
    expect(store.autenticado()).toBe(false);
  });

  it('agrega el JWT a las peticiones de la API', () => {
    store.establecer({ token: 'abc', permisos: [] });
    http.get('/api/v1/areas').subscribe();
    const { request, flush } = capturar('/api/v1/areas');
    expect(request.headers.get('Authorization')).toBe('Bearer abc');
    flush([]);
  });

  it('no envía el JWT a otros dominios ni al login', () => {
    store.establecer({ token: 'abc', permisos: [] });
    for (const url of ['https://archivos.example.com/manual.pdf', LOGIN]) {
      http.get(url).subscribe();
      const { request, flush } = capturar(url);
      expect(request.headers.has('Authorization')).toBe(false);
      flush(null);
    }
  });

  it('ante un 401 cierra la sesión y lleva al ingreso una sola vez', () => {
    store.establecer({ token: 'vencido', permisos: [] });
    http.get('/api/v1/a').subscribe({ error: () => undefined });
    http.get('/api/v1/b').subscribe({ error: () => undefined });
    servidor.expectOne('/api/v1/a').flush(null, NO_AUTORIZADO);
    servidor.expectOne('/api/v1/b').flush(null, NO_AUTORIZADO);

    expect(store.autenticado()).toBe(false);
    expect(navegar).toHaveBeenCalledExactlyOnceWith(['/ingresar'], {
      queryParams: { volver: '/' },
    });
  });

  it('un 401 que llega tarde no cierra una sesión nueva', () => {
    store.establecer({ token: 'viejo', permisos: [] });
    http.get('/api/v1/lenta').subscribe({ error: () => undefined });
    store.establecer({ token: 'nuevo', permisos: [] });
    servidor.expectOne('/api/v1/lenta').flush(null, NO_AUTORIZADO);
    expect(store.token()).toBe('nuevo');
  });

  it('un 403 o un fallo del servidor no cierra la sesión', () => {
    store.establecer({ token: 'abc', permisos: [] });
    for (const status of [403, 503]) {
      http.get('/api/v1/areas').subscribe({ error: () => undefined });
      servidor.expectOne('/api/v1/areas').flush(null, { status, statusText: 'Error' });
    }
    expect(store.autenticado()).toBe(true);
  });

  function capturar(url: string) {
    const peticion = servidor.expectOne(url);
    return {
      request: peticion.request,
      flush: (cuerpo: object | null) => peticion.flush(cuerpo),
    };
  }
});
