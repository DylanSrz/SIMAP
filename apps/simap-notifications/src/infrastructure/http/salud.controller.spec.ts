import { INestApplication, Logger } from '@nestjs/common';
import { Test } from '@nestjs/testing';
import type { Server } from 'node:http';
import request from 'supertest';
import { DataSource } from 'typeorm';
import { SaludController } from './salud.controller';

describe('GET /health', () => {
  const query = jest.fn();
  let app: INestApplication<Server>;

  beforeAll(async () => {
    jest.spyOn(Logger.prototype, 'error').mockImplementation();
    const modulo = await Test.createTestingModule({
      controllers: [SaludController],
      providers: [{ provide: DataSource, useValue: { query } }],
    }).compile();
    app = modulo.createNestApplication();
    await app.init();
  });

  afterAll(() => app.close());

  it('responde 200 si PostgreSQL contesta', async () => {
    query.mockResolvedValue([{}]);

    await request(app.getHttpServer())
      .get('/health')
      .expect(200, { status: 'ok', database: 'ok' });
  });

  it('responde 503 sin mostrar el detalle si PostgreSQL falla', async () => {
    query.mockRejectedValue(new Error('connect ECONNREFUSED 10.0.0.5:5432'));

    await request(app.getHttpServer())
      .get('/health')
      .expect(503, { status: 'error', database: 'error' });
  });
});
