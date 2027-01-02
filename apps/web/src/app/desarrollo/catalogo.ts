import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { SesionStore } from '../core/auth/sesion.store';
import { Aviso } from '../shared/ui/aviso';
import { Boton } from '../shared/ui/boton';
import { Campo } from '../shared/ui/campo';
import { EstadoCarga, EstadoError, EstadoVacio } from '../shared/ui/estados';
import { Modal } from '../shared/ui/modal';
import { Celda, Columna, Tabla } from '../shared/ui/tabla';
import { ROLES_DEMO, RolDemo } from './sesiones-demo';

interface MotorDemo {
  readonly codigo: string;
  readonly nombre: string;
  readonly puntaje: number;
}

/** Muestra los componentes base y permite entrar con cada rol sin backend. */
@Component({
  selector: 'simap-catalogo',
  imports: [Aviso, Boton, Campo, Celda, EstadoCarga, EstadoError, EstadoVacio, Modal, Tabla],
  template: `
    <main class="mx-auto flex max-w-4xl flex-col gap-10 p-4 py-8 lg:p-8">
      <header>
        <h1 class="text-2xl font-bold">Componentes base</h1>
        <p class="mt-1 text-sm">Solo existe en desarrollo. Los datos son ficticios.</p>
      </header>

      <section>
        <h2 class="mb-3 text-lg font-semibold">Entrar con un rol de prueba</h2>
        <div class="flex flex-wrap gap-3">
          @for (rol of roles; track rol.nombre) {
            <button simapBoton type="button" variante="secundario" (click)="entrar(rol)">
              {{ rol.nombre }}
            </button>
          }
        </div>
      </section>

      <section>
        <h2 class="mb-3 text-lg font-semibold">Botón y modal</h2>
        <div class="flex flex-wrap gap-3">
          <button simapBoton type="button" (click)="modalAbierto.set(true)">Abrir modal</button>
          <button simapBoton type="button" variante="secundario">Secundario</button>
          <button simapBoton type="button" variante="peligro">Peligro</button>
          <button simapBoton type="button" variante="texto">Texto</button>
          <button simapBoton type="button" cargando>Guardando</button>
          <button simapBoton type="button" disabled>Deshabilitado</button>
        </div>
        <simap-modal titulo="Rechazar la orden" [(abierto)]="modalAbierto">
          <p class="text-sm">El técnico verá el motivo y la orden volverá a ejecución.</p>
          <ng-container pie>
            <button
              simapBoton
              type="button"
              variante="secundario"
              (click)="modalAbierto.set(false)"
            >
              Cancelar
            </button>
            <button simapBoton type="button" variante="peligro" (click)="modalAbierto.set(false)">
              Rechazar orden
            </button>
          </ng-container>
        </simap-modal>
      </section>

      <section>
        <h2 class="mb-3 text-lg font-semibold">Campo con validación</h2>
        <form class="flex max-w-md flex-col gap-4" (submit)="validar($event)">
          <simap-campo
            etiqueta="Código del motor"
            ayuda="Está en la placa del equipo."
            ejemplo="MOT-001"
            [control]="formulario.controls.codigo"
          />
          <simap-campo
            etiqueta="Correo del responsable"
            tipo="email"
            autocompletar="email"
            [control]="formulario.controls.correo"
          />
          <button simapBoton type="submit" class="self-start">Validar</button>
        </form>
      </section>

      <section>
        <h2 class="mb-3 text-lg font-semibold">Aviso</h2>
        <div class="flex flex-col gap-3">
          <simap-aviso>La lectura se actualiza cada minuto.</simap-aviso>
          <simap-aviso tipo="exito" titulo="Orden aprobada">La máquina vuelve a verde.</simap-aviso>
          <simap-aviso tipo="advertencia">Faltan 48 horas para el preventivo.</simap-aviso>
          @if (avisoVisible()) {
            <simap-aviso tipo="error" cerrable (cerrar)="avisoVisible.set(false)">
              No se pudo guardar el reporte.
            </simap-aviso>
          }
        </div>
      </section>

      <section>
        <h2 class="mb-3 text-lg font-semibold">Tabla</h2>
        <simap-tabla
          descripcion="Motores de ejemplo"
          [filas]="motores"
          [columnas]="columnas"
          [clave]="codigoDe"
        >
          <ng-container *simapCelda="'nombre'; de: motores; let motor">
            <strong>{{ motor.nombre }}</strong>
          </ng-container>
        </simap-tabla>
      </section>

      <section>
        <h2 class="mb-3 text-lg font-semibold">Estados de carga, vacío y error</h2>
        <div class="grid gap-4 md:grid-cols-3">
          <simap-estado-carga class="rounded-xl border border-neutro/30" />
          <simap-estado-vacio
            class="rounded-xl border border-neutro/30"
            titulo="Todavía no hay motores"
            descripcion="Registra el primero con los datos de su placa."
          />
          <simap-estado-error
            class="rounded-xl border border-neutro/30"
            mensaje="No hay conexión con el servidor."
          />
        </div>
      </section>
    </main>
  `,
})
export class Catalogo {
  private readonly store = inject(SesionStore);
  private readonly router = inject(Router);

  protected readonly roles = ROLES_DEMO;
  protected readonly modalAbierto = signal(false);
  protected readonly avisoVisible = signal(true);

  protected readonly formulario = new FormGroup({
    codigo: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(3)],
    }),
    correo: new FormControl('', { nonNullable: true, validators: Validators.email }),
  });

  protected readonly motores: readonly MotorDemo[] = [
    { codigo: 'MOT-001', nombre: 'Motor bomba centrífuga', puntaje: 92 },
    { codigo: 'MOT-002', nombre: 'Motor banda transportadora', puntaje: 58 },
    { codigo: 'MOT-003', nombre: 'Motor compresor', puntaje: 31 },
  ];
  protected readonly columnas: readonly Columna<MotorDemo>[] = [
    { clave: 'codigo', titulo: 'Código', valor: (motor) => motor.codigo },
    { clave: 'nombre', titulo: 'Motor' },
    { clave: 'puntaje', titulo: 'Salud', numerica: true, valor: (motor) => motor.puntaje },
  ];
  protected readonly codigoDe = (motor: MotorDemo) => motor.codigo;

  protected entrar({ permisos }: RolDemo): void {
    this.store.establecer({ token: 'token-demo', permisos });
    void this.router.navigateByUrl('/');
  }

  protected validar(evento: Event): void {
    evento.preventDefault();
    this.formulario.markAllAsTouched();
  }
}
