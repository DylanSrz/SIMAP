import { DataSource, DataSourceOptions } from 'typeorm';
import { CrearNotificacion1798641000000 } from './migraciones/1798641000000-crear-notificacion';
import { NotificacionOrmEntity } from './notificacion.orm-entity';

const ESQUEMA = 'notificaciones';

export function opcionesBaseDeDatos(url: string): DataSourceOptions {
  return {
    type: 'postgres',
    url,
    connectTimeoutMS: 3000,
    // También ubica aquí la tabla `migrations`: public es de simap-core.
    schema: ESQUEMA,
    entities: [NotificacionOrmEntity],
    migrations: [CrearNotificacion1798641000000],
    // La tabla solo cambia con migraciones, nunca a partir de la entidad.
    synchronize: false,
  };
}

/** Conecta, crea el esquema si falta y aplica las migraciones pendientes. */
export async function conectarYMigrar(
  opciones?: DataSourceOptions,
): Promise<DataSource> {
  if (!opciones) {
    throw new Error('Faltan las opciones de la base de datos');
  }
  const conexion = await new DataSource(opciones).initialize();
  try {
    // TypeORM no crea el esquema y lo necesita para su tabla de migraciones.
    await conexion.query(`CREATE SCHEMA IF NOT EXISTS ${ESQUEMA}`);
    await conexion.runMigrations();
    return conexion;
  } catch (error) {
    await conexion.destroy();
    throw error;
  }
}
