import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormControl, Validators } from '@angular/forms';
import { Boton } from './boton';
import { Campo } from './campo';
import { mensajeDeError } from './mensajes-validacion';
import { Modal } from './modal';
import { Celda, Columna, Tabla } from './tabla';

async function crear<T>(tipo: new () => T) {
  const fixture = TestBed.createComponent(tipo);
  await fixture.whenStable();
  return { fixture, prueba: fixture.componentInstance, html: fixture.nativeElement as HTMLElement };
}

describe('Boton', () => {
  @Component({
    imports: [Boton],
    template: `<button simapBoton [cargando]="cargando()">Guardar</button>`,
  })
  class Prueba {
    readonly cargando = signal(false);
  }

  it('se bloquea mientras carga', async () => {
    const { fixture, prueba, html } = await crear(Prueba);
    const boton = html.querySelector('button')!;
    expect(boton.disabled).toBe(false);
    prueba.cargando.set(true);
    await fixture.whenStable();
    expect(boton.disabled).toBe(true);
    expect(boton.getAttribute('aria-busy')).toBe('true');
  });
});

describe('Campo', () => {
  @Component({
    imports: [Campo],
    template: `<simap-campo etiqueta="Código" ayuda="Está en la placa" [control]="control" />`,
  })
  class Prueba {
    readonly control = new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(3)],
    });
  }

  it('muestra el error al tocarlo, lo enlaza y lo quita al corregir', async () => {
    const { fixture, prueba, html } = await crear(Prueba);
    const entrada = html.querySelector('input')!;
    expect(html.querySelector('label')!.htmlFor).toBe(entrada.id);
    expect(html.textContent).toContain('Está en la placa');

    prueba.control.markAsTouched();
    await fixture.whenStable();
    const error = html.querySelector(`[id="${entrada.getAttribute('aria-describedby')}"]`);
    expect(error?.textContent).toContain('Este dato es obligatorio.');
    expect(entrada.getAttribute('aria-invalid')).toBe('true');

    entrada.value = 'MOT-001';
    entrada.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(prueba.control.value).toBe('MOT-001');
    expect(entrada.hasAttribute('aria-invalid')).toBe(false);
  });

  it('usa el texto del servidor y tiene un mensaje por defecto', () => {
    expect(mensajeDeError({ servidor: 'Ese código ya existe.' })).toBe('Ese código ya existe.');
    expect(mensajeDeError({ otro: true })).toBe('Este dato no es válido.');
    expect(mensajeDeError(null)).toBeNull();
  });
});

describe('Tabla', () => {
  interface Motor {
    codigo: string;
    horas: number | null;
  }

  @Component({
    imports: [Celda, Tabla],
    template: `
      <simap-tabla
        descripcion="Motores"
        [filas]="filas()"
        [columnas]="columnas"
        [clave]="clave"
        [cargando]="cargando()"
        [error]="error()"
        (reintentar)="reintentos = reintentos + 1"
      >
        <ng-container *simapCelda="'codigo'; de: filas(); let motor">
          <em>{{ motor.codigo }}</em>
        </ng-container>
      </simap-tabla>
    `,
  })
  class Prueba {
    readonly filas = signal<Motor[]>([]);
    readonly cargando = signal(true);
    readonly error = signal<string | null>(null);
    readonly columnas: Columna<Motor>[] = [
      { clave: 'codigo', titulo: 'Código' },
      { clave: 'horas', titulo: 'Horas', valor: (m) => m.horas },
    ];
    readonly clave = (motor: Motor) => motor.codigo;
    reintentos = 0;
  }

  it('pasa por carga, error, vacío y datos', async () => {
    const { fixture, prueba, html } = await crear(Prueba);
    expect(html.querySelector('[role=status]')?.textContent).toContain('Cargando…');

    prueba.cargando.set(false);
    prueba.error.set('Sin conexión');
    await fixture.whenStable();
    expect(html.querySelector('[role=alert]')?.textContent).toContain('Sin conexión');
    html.querySelector('button')!.click();
    expect(prueba.reintentos).toBe(1);

    prueba.error.set(null);
    await fixture.whenStable();
    expect(html.textContent).toContain('Todavía no hay registros.');

    prueba.filas.set([
      { codigo: 'MOT-001', horas: 0 },
      { codigo: 'MOT-002', horas: null },
    ]);
    await fixture.whenStable();
    const celdas = [...html.querySelectorAll('td')].map((td) => td.textContent?.trim());
    expect(celdas).toEqual(['MOT-001', '0', 'MOT-002', '—']);
    expect(html.querySelector('td em')).not.toBeNull();
  });
});

describe('Modal', () => {
  @Component({
    imports: [Modal],
    template: `<simap-modal titulo="Confirmar" [(abierto)]="abierto">¿Seguro?</simap-modal>`,
  })
  class Prueba {
    readonly abierto = signal(false);
  }

  it('abre y cierra el <dialog> y avisa cuando lo cierra el navegador', async () => {
    // jsdom no implementa los métodos de <dialog>.
    const prototipo = HTMLDialogElement.prototype;
    prototipo.showModal = function () {
      this.open = true;
    };
    prototipo.close = function () {
      this.open = false;
      this.dispatchEvent(new Event('close'));
    };

    const { fixture, prueba, html } = await crear(Prueba);
    const dialogo = html.querySelector('dialog')!;
    expect(dialogo.open).toBe(false);

    prueba.abierto.set(true);
    await fixture.whenStable();
    expect(dialogo.open).toBe(true);

    dialogo.close();
    expect(prueba.abierto()).toBe(false);
  });
});
