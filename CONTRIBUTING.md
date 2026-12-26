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

Tipos: `feat`, `fix`, `docs`, `test`, `refactor`, `chore`, `ci`. Ámbitos: `core`, `notif`, `eventos`, `ia`, `web`, `hw`, `infra`, `docs`.

Cada integrante hace sus propios commits: la evaluación de Riwi revisa la contribución individual en Git.

## Pull Requests

1. Un PR por historia o tarea, enlazado con `Closes #<issue>`.
2. Completa la plantilla, incluida la sección de uso de IA.
3. Pide revisión (CODEOWNERS asigna revisores según la carpeta).
4. El autor fusiona cuando otra persona aprobó y el CI está en verde; luego borra la rama. Nadie aprueba su propio PR.

## Integración continua (CI)

Cada PR hacia `develop` o `main`, y cada push a esas ramas, ejecuta `.github/workflows/ci.yml`. El CI verifica solo los servicios cuya carpeta en `apps/` cambió; si cambia el propio `ci.yml`, verifica todos. Un servicio que aún no tiene su archivo de proyecto se omite y queda anotado en el resumen de la ejecución.

El único check requerido para fusionar es **`ci-ok`**: queda en verde cuando ningún job falló ni se canceló. Un job omitido porque su carpeta no cambió cuenta como aprobado.

Para que el CI pueda verificar tu servicio, cumple este contrato:

| Stack | Servicios | Archivo que lo activa | Qué ejecuta el CI |
| --- | --- | --- | --- |
| Java 21 | `simap-core` | `pom.xml` | `./mvnw -B -ntp verify` |
| NestJS (Node 24) | `simap-notifications`, `simap-events` | `package.json` y `package-lock.json` | `npm ci`, `npm run lint`, `npm test -- --ci`, `npm run build` (si existe) |
| Python 3.12 | `simap-ai`, `simap-ai-audit` | `pyproject.toml` con el extra `dev` (incluye `ruff` y `pytest`) | `pip install -e ".[dev]"`, `ruff check .`, `pytest` |
| Angular (Node 24) | `web` | `package.json` y `package-lock.json` | `npm ci`, `npm run build`, `npm run test:ci` |

- El script `lint` de NestJS no debe usar `--fix`: en CI tiene que fallar si hay errores. Para corregir en local, usa un script aparte (`lint:fix`).
- `test:ci` en Angular corre las pruebas una sola vez y sin ventana. Con Vitest: `ng test --watch=false`. Con Karma: `ng test --watch=false --browsers=ChromeHeadless`.
- Las versiones de Node y Python están en el bloque `env` de `ci.yml`. Cambiarlas afecta a todos los servicios de ese stack.
- El repositorio usa hashes SHA-256 y `actions/checkout` no los soporta. Por eso el código se descarga con el step `&descargar`, que los demás jobs reutilizan con `*descargar`. No lo reemplaces por `actions/checkout`.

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
