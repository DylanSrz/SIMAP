import { INestApplication, Logger } from '@nestjs/common';
import { Test } from '@nestjs/testing';
import {
  PostgreSqlContainer,
  StartedPostgreSqlContainer,
} from '@testcontainers/postgresql';
import { DataSource } from 'typeorm';
import { AppModule } from './app.module';
import { EnviarNotificacion } from './application/enviar-notificacion';
import { RegistrarNotificacion } from './application/registrar-notificacion';
import { EstadoNotificacion } from './domain/estado-notificacion';
import { NuevaNotificacion } from './domain/notificacion';
import { conectarYMigrar } from './infrastructure/persistencia/base-de-datos';

const nueva = (
  cambios: Partial<NuevaNotificacion> = {},
): NuevaNotificacion => ({
  eventId: '5b1c0c2e-7a59-4a53-9d0c-0f6f0a3c1b11',
  routingKey: 'orden.asignada',
  destinatarioEmail: 'tecnico@planta.com',
  usuarioIdRef: '7',
  asunto: 'Te asignaron una orden',
  plantilla: 'orden-asignada',
  payload: { ordenId: 42, maquina: { nombre: 'Motor bomba 3' } },
  ...cambios,
});

// Requiere Docker: usa un PostgreSQL temporal, nunca el de tu .env.
describe('AppModule con PostgreSQL', () => {
  let postgres: StartedPostgreSqlContainer;
  let app: INestApplication;
  let bd: DataSource;
  let registrar: RegistrarNotificacion;
  let enviar: EnviarNotificacion;
  const urlOriginal = process.env.DATABASE_URL;

  const filas = () =>
    bd.query<Record<string, unknown>[]>(
      'SELECT * FROM notificaciones.notificacion',
    );

  beforeAll(async () => {
    jest.spyOn(Logger.prototype, 'log').mockImplementation();
    postgres = await new PostgreSqlContainer('postgres:16-alpine').start();
    process.env.DATABASE_URL = postgres.getConnectionUri();

    const modulo = await Test.createTestingModule({
      imports: [AppModule],
    }).compile();
    app = modulo.createNestApplication();
    await app.init();

    bd = app.get(DataSource);
    registrar = app.get(RegistrarNotificacion);
    enviar = app.get(EnviarNotificacion);
  }, 60_000);

  afterAll(async () => {
    await app?.close();
    await postgres?.stop();
    if (urlOriginal === undefined) delete process.env.DATABASE_URL;
    else process.env.DATABASE_URL = urlOriginal;
  });

  beforeEach(() => bd.query('TRUNCATE notificaciones.notificacion'));

  it('crea todo en su esquema y no deja nada en public', async () => {
    const tablas = await bd.query<{ tabla: string }[]>(
      `SELECT schemaname || '.' || tablename AS tabla FROM pg_tables
       WHERE schemaname IN ('public', 'notificaciones') ORDER BY 1`,
    );

    expect(tablas.map(({ tabla }) => tabla)).toEqual([
      'notificaciones.migrations',
      'notificaciones.notificacion',
    ]);
  });

  it('al volver a arrancar no repite las migraciones', async () => {
    const otra = await conectarYMigrar(bd.options);
    const aplicadas = await otra.query<unknown[]>(
      'SELECT * FROM notificaciones.migrations',
    );
    await otra.destroy();

    expect(aplicadas).toHaveLength(1);
  });

  it('la entidad coincide con las columnas de la migración', async () => {
    const columnas = await bd.query<{ column_name: string }[]>(
      `SELECT column_name FROM information_schema.columns
       WHERE table_schema = 'notificaciones' AND table_name = 'notificacion'`,
    );

    expect(
      bd.entityMetadatas[0].columns.map((c) => c.databaseName).sort(),
    ).toEqual(columnas.map((c) => c.column_name).sort());
  });

  it('registra, envía y guarda el resultado', async () => {
    const { notificacion, esNueva } = await registrar.ejecutar(nueva());
    expect(esNueva).toBe(true);
    expect(notificacion.datos).toMatchObject(nueva());

    await enviar.ejecutar(notificacion);

    const [fila] = await filas();
    expect(fila).toMatchObject({
      id: notificacion.datos.id,
      estado: EstadoNotificacion.ENVIADA,
      intentos: 1,
      payload: nueva().payload,
    });
    expect(fila.message_id_ses).toMatch(/^consola-/);
    expect(fila.enviada_en).toBeInstanceOf(Date);
  });

  it('un evento repetido devuelve la que ya se envió', async () => {
    const primera = await registrar.ejecutar(nueva());
    await enviar.ejecutar(primera.notificacion);

    const repetida = await registrar.ejecutar(nueva());

    expect(repetida.esNueva).toBe(false);
    expect(repetida.notificacion.datos).toMatchObject({
      id: primera.notificacion.datos.id,
      estado: EstadoNotificacion.ENVIADA,
    });
  });

  it('20 llegadas simultáneas del mismo evento crean una sola fila', async () => {
    const resultados = await Promise.all(
      Array.from({ length: 20 }, () => registrar.ejecutar(nueva())),
    );

    expect(resultados.filter((r) => r.esNueva)).toHaveLength(1);
    expect(await filas()).toHaveLength(1);
  });

  it('falla al actualizar una notificación que ya no existe', async () => {
    const { notificacion } = await registrar.ejecutar(nueva());
    await bd.query('TRUNCATE notificaciones.notificacion');

    await expect(enviar.ejecutar(notificacion)).rejects.toThrow('No existe');
  });
});
