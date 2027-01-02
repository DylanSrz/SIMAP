import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';
import { Permiso } from './core/auth/permisos';
import { SesionStore } from './core/auth/sesion.store';

describe('rutas y permisos', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter(routes, withComponentInputBinding()), provideHttpClient()],
    });
  });

  function ingresar(permisos: Permiso[]): void {
    TestBed.inject(SesionStore).establecer({ token: 't', permisos });
  }

  async function abrir(url: string) {
    const arnes = await RouterTestingHarness.create();
    await arnes.navigateByUrl(url);
    return { url: TestBed.inject(Router).url, html: arnes.fixture.nativeElement as HTMLElement };
  }

  it('sin sesión lleva al ingreso y recuerda la página', async () => {
    expect((await abrir('/maquinas')).url).toBe('/ingresar?volver=%2Fmaquinas');
  });

  it('al cerrar sesión vuelve al ingreso y no deja regresar', async () => {
    ingresar(['MAQUINA_VER']);
    const { html } = await abrir('/maquinas');
    [...html.querySelectorAll('button')]
      .find((boton) => boton.textContent?.includes('Cerrar sesión'))!
      .click();
    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/ingresar'));
    await TestBed.inject(Router).navigateByUrl('/maquinas');
    expect(TestBed.inject(Router).url).toBe('/ingresar?volver=%2Fmaquinas');
  });

  it('sin el permiso de la sección lleva a la página de aviso', async () => {
    ingresar(['MAQUINA_VER']);
    expect((await abrir('/usuarios')).url).toBe('/sin-permiso');
  });

  it('basta con uno de los permisos de la sección', async () => {
    ingresar(['ORDEN_APROBAR']);
    const { url, html } = await abrir('/mantenimientos');
    expect(url).toBe('/mantenimientos');
    expect(html.querySelector('h1')?.textContent).toContain('Mantenimientos');
  });

  it('el inicio es el panel y, sin ese permiso, la primera sección del usuario', async () => {
    ingresar(['ASISTENTE_USAR', 'MAQUINA_VER', 'DASHBOARD_VER']);
    expect((await abrir('/')).url).toBe('/panel');
    ingresar(['ASISTENTE_USAR', 'ORDEN_EJECUTAR', 'MAQUINA_VER']);
    await TestBed.inject(Router).navigateByUrl('/');
    expect(TestBed.inject(Router).url).toBe('/maquinas');
  });

  it('sin permisos solo quedan las secciones abiertas a todos', async () => {
    ingresar([]);
    expect((await abrir('/')).url).toBe('/notificaciones');
  });

  it('el menú agrupa solo las secciones permitidas', async () => {
    ingresar(['ANOMALIA_REPORTAR', 'MAQUINA_VER', 'ASISTENTE_USAR', 'DASHBOARD_VER']);
    const { html } = await abrir('/');
    const textos = (selector: string) =>
      [...html.querySelectorAll(selector)].map((elemento) => elemento.textContent?.trim());
    expect(textos('aside nav p')).toEqual([
      'Inteligencia artificial',
      'General',
      'Operaciones',
      'Recursos',
      'Comunicación',
    ]);
    expect(textos('aside a')).toEqual([
      'Asistente IA',
      'Panel principal',
      'Máquinas',
      'Reportes e incidentes',
      'Manuales y documentación',
      'Notificaciones',
    ]);
  });
});
