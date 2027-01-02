import { Module } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { TypeOrmModule } from '@nestjs/typeorm';
import { EnviarNotificacion } from '../application/enviar-notificacion';
import { EmailSenderPort } from '../application/puertos/email-sender.port';
import { NotificacionRepositoryPort } from '../application/puertos/notificacion-repository.port';
import { RegistrarNotificacion } from '../application/registrar-notificacion';
import { crearEmailSender } from './correo/crear-email-sender';
import { NotificacionOrmEntity } from './persistencia/notificacion.orm-entity';
import { TypeOrmNotificacionRepository } from './persistencia/typeorm-notificacion.repository';

/** Une cada puerto con su adaptador y construye los casos de uso. */
@Module({
  imports: [TypeOrmModule.forFeature([NotificacionOrmEntity])],
  providers: [
    {
      provide: NotificacionRepositoryPort,
      useClass: TypeOrmNotificacionRepository,
    },
    {
      provide: EmailSenderPort,
      inject: [ConfigService],
      useFactory: (config: ConfigService) =>
        crearEmailSender(config.get<string>('NODE_ENV')),
    },
    {
      provide: RegistrarNotificacion,
      inject: [NotificacionRepositoryPort],
      useFactory: (repositorio: NotificacionRepositoryPort) =>
        new RegistrarNotificacion(repositorio),
    },
    {
      provide: EnviarNotificacion,
      inject: [NotificacionRepositoryPort, EmailSenderPort],
      useFactory: (
        repositorio: NotificacionRepositoryPort,
        correo: EmailSenderPort,
      ) => new EnviarNotificacion(repositorio, correo),
    },
  ],
  exports: [RegistrarNotificacion, EnviarNotificacion],
})
export class NotificacionesModule {}
