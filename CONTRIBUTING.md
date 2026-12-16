# Cómo trabajamos en SIMAP

## Ramas (GitFlow)

| Rama | Para qué | Se crea desde | Se fusiona en |
| --- | --- | --- | --- |
| `main` | Solo lo que está desplegado | — | — |
| `develop` | Integración del sprint | `main` | `main` (vía `release/*`) |
| `feature/<issue>-<descripcion>` | Una historia o tarea | `develop` | `develop` |
| `release/x.y` | Preparar una entrega | `develop` | `main` y `develop` |
| `hotfix/<issue>-<descripcion>` | Arreglo urgente en producción | `main` | `main` y `develop` |

Ejemplo: `feature/12-crear-orden-preventiva`.

`main` y `develop` están protegidas: nadie hace push directo; todo entra por Pull Request con al menos una aprobación de otra persona y con las conversaciones resueltas.

## Commits

Usamos [Conventional Commits](https://www.conventionalcommits.org/es/v1.0.0/) con el ámbito del servicio y el número del issue:

```
feat(core): genera orden preventiva al cumplir intervalo #12
fix(notif): reintenta envío de correo fallido #30
docs(readme): agrega pasos de instalación #5
```

Tipos: `feat`, `fix`, `docs`, `test`, `refactor`, `chore`, `ci`. Ámbitos: `core`, `notif`, `eventos`, `ia`, `mqtt`, `web`, `hw`, `infra`, `docs`.

Cada integrante hace sus propios commits: la evaluación de Riwi revisa la contribución individual en Git.

## Pull Requests

1. Un PR por historia o tarea, enlazado con `Closes #<issue>`.
2. Completa la plantilla, incluida la sección de uso de IA.
3. Pide revisión (CODEOWNERS asigna revisores según la carpeta).
4. El autor fusiona cuando otra persona aprobó y el CI está en verde; luego borra la rama. Nadie aprueba su propio PR.

## Definición de hecho

- Cumple los criterios de aceptación del issue.
- Tiene pruebas del dominio cuando cambia una regla de negocio.
- Actualiza la documentación o el contrato de API/eventos si los cambia.
- Está desplegado en el entorno de la nube.
- Lo puede explicar cualquier integrante del equipo.

## Seguridad

Ningún secreto en el repositorio (`.env`, llaves, tokens). Van en GitHub Secrets o en las variables de AWS.

## Ceremonias

Sprints de una semana, de lunes a domingo, hasta la entrega del 10 de enero. Planning al inicio de cada semana, daily de 15 minutos, review y retro al cierre. Cada una deja un acta en Notion.
