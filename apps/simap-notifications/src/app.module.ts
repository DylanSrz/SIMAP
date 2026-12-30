import { Module } from '@nestjs/common';
import { ConfigModule, ConfigService } from '@nestjs/config';
import { TypeOrmModule } from '@nestjs/typeorm';
import { SaludController } from './infrastructure/http/salud.controller';
import { NotificacionesModule } from './infrastructure/notificaciones.module';
import {
  conectarYMigrar,
  opcionesBaseDeDatos,
} from './infrastructure/persistencia/base-de-datos';

@Module({
  imports: [
    ConfigModule.forRoot({ isGlobal: true }),
    TypeOrmModule.forRootAsync({
      inject: [ConfigService],
      useFactory: (config: ConfigService) =>
        opcionesBaseDeDatos(config.getOrThrow<string>('DATABASE_URL')),
      dataSourceFactory: conectarYMigrar,
    }),
    NotificacionesModule,
  ],
  controllers: [SaludController],
})
export class AppModule {}
