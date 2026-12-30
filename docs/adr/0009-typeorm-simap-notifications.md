# ADR 0009: TypeORM para la persistencia de simap-notifications

- Estado: propuesta
- Fecha: 2026-12-30
- Relacionada con: [issue #63](https://github.com/DylanSrz/SIMAP/issues/63), [ADR 0002](0002-solo-postgresql.md) y [ADR 0003](0003-arquitectura-microservicios.md)

## Contexto

`simap-notifications` guarda cada notificación en `notificaciones.notificacion`, dentro de la misma instancia PostgreSQL que `simap-core` pero con esquema y migraciones propias. Hace falta una forma de acceder a la tabla y de versionar sus cambios desde NestJS.

Se compararon dos opciones:

- `pg` con `node-pg-migrate`: SQL directo, parecido a JDBC y Flyway en `simap-core`.
- TypeORM: integración oficial con NestJS (`@nestjs/typeorm`), con repositorios y migraciones en una sola herramienta.

## Decisión

Se adopta TypeORM con el controlador `pg`, y `@nestjs/config` para leer las variables de entorno. En desarrollo se agrega `@testcontainers/postgresql`, la misma estrategia de pruebas de `simap-core`.

- La entidad de TypeORM vive en `infrastructure` y se convierte en la entidad de dominio dentro del repositorio. `domain` y `application` no importan TypeORM; ESLint lo impide.
- Las migraciones se escriben en SQL y se aplican al arrancar el servicio. `synchronize` queda desactivado.
- El historial de migraciones se guarda en el esquema `notificaciones`. El esquema `public` pertenece a `simap-core`, y Flyway espera encontrarlo vacío la primera vez.

## Consecuencias

- Hay dos clases para la misma tabla, la de dominio y la de TypeORM, que se deben mantener alineadas. Una prueba compara la entidad con las columnas de la migración.
- Las pruebas de integración necesitan Docker.
- Con varias instancias del servicio, las migraciones deberían aplicarse en un paso previo al despliegue. En el MVP hay una sola.
