import { Test } from '@nestjs/testing';
import { AppModule } from './app.module';

describe('AppModule', () => {
  it('arranca con todas sus dependencias resueltas', async () => {
    const modulo = await Test.createTestingModule({
      imports: [AppModule],
    }).compile();
    const app = modulo.createNestApplication();

    await expect(app.init()).resolves.toBeDefined();
    await app.close();
  });
});
