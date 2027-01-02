import { Injectable } from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { Repository } from 'typeorm';
import type { QueryDeepPartialEntity } from 'typeorm';
import {
  NotificacionRepositoryPort,
  ResultadoRegistro,
} from '../../application/puertos/notificacion-repository.port';
import { Notificacion } from '../../domain/notificacion';
import { NotificacionOrmEntity } from './notificacion.orm-entity';

@Injectable()
export class TypeOrmNotificacionRepository extends NotificacionRepositoryPort {
  constructor(
    @InjectRepository(NotificacionOrmEntity)
    private readonly filas: Repository<NotificacionOrmEntity>,
  ) {
    super();
  }

  async guardarSiNoExiste(
    notificacion: Notificacion,
  ): Promise<ResultadoRegistro> {
    // orIgnore() genera ON CONFLICT DO NOTHING: si ya existe, no devuelve filas.
    const insercion = await this.filas
      .createQueryBuilder()
      .insert()
      .values(aColumnas(notificacion))
      .orIgnore()
      .returning('id')
      .execute();
    const esNueva = (insercion.raw as unknown[]).length > 0;

    const { eventId, destinatarioEmail } = notificacion.datos;
    const fila = await this.filas.findOneByOrFail({
      eventId,
      destinatarioEmail,
    });
    return { notificacion: Notificacion.desdePersistencia(fila), esNueva };
  }

  async actualizar(notificacion: Notificacion): Promise<void> {
    const { id, estado, intentos, ultimoError, mensajeId, enviadaEn } =
      notificacion.datos;
    if (id === null) {
      throw new Error('No se puede actualizar una notificación sin guardar');
    }

    const { affected } = await this.filas.update(
      { id },
      { estado, intentos, ultimoError, mensajeId, enviadaEn },
    );
    if (affected !== 1) {
      throw new Error(`No existe la notificación ${id}`);
    }
  }
}

/** Sin id, para que lo asigne la base de datos. */
function aColumnas({
  datos,
}: Notificacion): QueryDeepPartialEntity<NotificacionOrmEntity> {
  return {
    ...datos,
    id: undefined,
  } as QueryDeepPartialEntity<NotificacionOrmEntity>;
}
