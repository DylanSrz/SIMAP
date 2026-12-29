# ADR 0008: BCrypt para el administrador semilla de simap-core

- Estado: propuesta, pendiente de aprobación del equipo
- Fecha: 2026-12-29
- Relacionada con: [issue #100](https://github.com/DylanSrz/SIMAP/issues/100), [PR #103](https://github.com/DylanSrz/SIMAP/pull/103) e [issue #31](https://github.com/DylanSrz/SIMAP/issues/31)

## Contexto

La inicialización del administrador semilla requiere generar un hash de contraseña que pueda verificarse en el futuro inicio de sesión. PostgreSQL recibe únicamente ese hash. Falta la confirmación explícita del equipo sobre este ADR y la incorporación de la dependencia.

## Decisión

Se propone formalizar el uso de `spring-security-crypto`, ya incorporada en la rama de la issue #100 y con versión gestionada por Spring Boot. Este módulo proporciona `BCryptPasswordEncoder` y permite limitar el alcance a la generación del hash, dejando la integración completa de Spring Security para el trabajo de autenticación.

El caso de uso depende del puerto `GeneradorHashContrasena`. El adaptador de infraestructura lo implementa con BCrypt, sal aleatoria y un coste inicial de 12.

## Consecuencias

- El hash almacena el coste y la sal necesarios para verificarlo. La issue #31 podrá verificar las contraseñas con un codificador BCrypt compatible.
- El coste 12 aumenta el trabajo por operación y queda sujeto a mediciones de rendimiento en despliegue.
- BCrypt admite hasta 72 bytes por contraseña. El dominio comprueba este límite en UTF-8 antes de generar el hash.
