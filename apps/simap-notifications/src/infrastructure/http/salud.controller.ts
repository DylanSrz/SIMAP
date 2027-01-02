import {
  Controller,
  Get,
  Logger,
  ServiceUnavailableException,
} from '@nestjs/common';
import { DataSource } from 'typeorm';

export interface EstadoSalud {
  status: 'ok' | 'error';
  database: 'ok' | 'error';
}

@Controller('health')
export class SaludController {
  private readonly logger = new Logger(SaludController.name);

  constructor(private readonly baseDeDatos: DataSource) {}

  @Get()
  async consultar(): Promise<EstadoSalud> {
    try {
      await this.baseDeDatos.query('SELECT 1');
      return { status: 'ok', database: 'ok' };
    } catch (error) {
      // El detalle va al log: la respuesta es pública y no debe exponerlo.
      this.logger.error('PostgreSQL no responde', error);
      const estado: EstadoSalud = { status: 'error', database: 'error' };
      throw new ServiceUnavailableException(estado);
    }
  }
}
