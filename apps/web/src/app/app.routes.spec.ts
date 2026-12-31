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
    expect((await abrir('/motores')).url).toBe('/ingresar?volver=%2Fmotores');
  });

  it('al cerrar sesión vuelve al ingreso y no deja regresar', async () => {
    ingresar(['MAQUINA_VER']);
    const { html } = await abrir('/motores');
    [...html.querySelectorAll('button')]
      .find((boton) => boton.textContent?.includes('Cerrar sesión'))!
      .click();
    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/ingresar'));
    await TestBed.inject(Router).navigateByUrl('/motores');
    expect(TestBed.inject(Router).url).toBe('/ingresar?volver=%2Fmotores');
  });

  it('sin el permiso de la sección lleva a la página de aviso', async () => {
    ingresar(['MAQUINA_VER']);
    expect((await abrir('/usuarios')).url).toBe('/sin-permiso');
  });

  it('basta con uno de los permisos de la sección', async () => {
    ingresar(['ORDEN_APROBAR']);
    const { url, html } = await abrir('/ordenes');
    expect(url).toBe('/ordenes');
    expect(html.querySelector('h1')?.textContent).toContain('Órdenes');
  });

  it('el inicio lleva a la primera sección permitida', async () => {
    ingresar(['ORDEN_EJECUTAR', 'MAQUINA_VER']);
    expect((await abrir('/')).url).toBe('/ordenes');
  });

  it('sin permisos, el inicio no entra en un ciclo', async () => {
    ingresar([]);
    expect((await abrir('/')).url).toBe('/sin-permiso');
  });

  it('el menú muestra solo las secciones permitidas', async () => {
    ingresar(['ANOMALIA_REPORTAR', 'MAQUINA_VER', 'ASISTENTE_USAR', 'DASHBOARD_VER']);
    const { html } = await abrir('/');
    const enlaces = [...html.querySelectorAll('aside a')].map((a) => a.textContent?.trim());
    expect(enlaces).toEqual(['Dashboard', 'Reportes de anomalías', 'Motores']);
  });
});