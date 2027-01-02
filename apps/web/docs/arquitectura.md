# Arquitectura del frontend

Organización por funcionalidad (*feature-based*) con componentes reutilizables (*component-based*). La arquitectura hexagonal de los microservicios no se aplica aquí.

## Carpetas

```
src/app/
  core/          Una sola vez en la app: sesión, permisos, HTTP y secciones del menú
  shared/ui/     Componentes base sin conocimiento del negocio
  layouts/       Estructura de las pantallas con sesión: encabezado y menú
  features/      Una carpeta por funcionalidad
  desarrollo/    Catálogo y roles de prueba. No llega a producción
```

| Carpeta | Puede importar de |
| --- | --- |
| `shared` | Nada del proyecto |
| `core` | `shared` |
| `layouts` | `core`, `shared` |
| `features/<x>` | `core`, `shared` y su propia carpeta. Nunca otra feature |

## SOLID en la práctica

| Principio | Cómo se aplica |
| --- | --- |
| Responsabilidad única | `SesionStore` guarda el estado, `AuthApi` llama al servidor y `SesionService` coordina |
| Abierto/cerrado | Una sección nueva se agrega en `secciones.ts`, sin tocar el menú ni el guard |
| Sustitución de Liskov | `simapBoton` se aplica sobre un `<button>` nativo y conserva su comportamiento |
| Segregación de interfaces | `permisoGuard` recibe solo permisos, no la sesión completa |
| Inversión de dependencias | Los servicios llegan por `inject()` y las pruebas los pueden reemplazar |

## Nombres

- Archivos en kebab-case: `menu-lateral.ts`, `auth.interceptor.ts`.
- Negocio en español. Términos de Angular en inglés: `guard`, `interceptor`, `store`.
- Selectores con el prefijo `simap-`.
- Pruebas junto al código, terminadas en `.spec.ts`.

## Sesión y JWT

Sigue los ADR [0010](../../../docs/adr), 0011 y 0012.

- `SesionService.ingresar()` llama a `POST /api/auth/login` con `correo` y `contrasena`.
- Los permisos se leen del JWT. El frontend no comprueba la firma: eso lo hace `simap-core`.
- El token vive solo en memoria y viaja en `Authorization: Bearer`. Nunca se envía al login ni a otros dominios, como S3.
- No hay renovación. Al vencer el token o recargar la página, hay que ingresar de nuevo.
- No se usan cookies, así que no hace falta protección CSRF.

Ante un 401, `authInterceptor` borra la sesión y lleva a `/ingresar?volver=<ruta>`. Un 403, un 5xx o un fallo de red no cierran la sesión.

Orden de los interceptores: `errorInterceptor` (mensaje para el usuario), `cargaInterceptor` (barra de carga) y `authInterceptor` (JWT).

Los interceptores solo actúan sobre `HttpClient`. `EventSource` no permite enviar el JWT, así que las lecturas en tiempo real necesitan un cliente SSE que sí agregue la cabecera (ADR 0012).

Las rutas de la API son relativas. En desarrollo las resuelve el proxy. En producción falta definir si Amplify redirige `/api/*` al backend o si se usa CORS (issue #111).

## Permisos

Se decide por permiso, nunca por nombre de rol, porque los roles se pueden editar. Ni siquiera el Administrador tiene los 14 permisos.

- `sesionGuard` exige sesión en todo lo privado.
- `permisoGuard([...])` exige al menos uno de los permisos.
- `core/navegacion/secciones.ts` define los permisos de cada sección. Los usan el menú y las rutas.

Los guards solo ocultan pantallas. El backend valida cada petición.

## Agregar una pantalla

1. Crea `features/maquinas/` con `maquinas.routes.ts`, que exporta `rutas`.
2. En `app.routes.ts`, agrégala a `PANTALLAS`:

   ```ts
   maquinas: () => import('./features/maquinas/maquinas.routes').then((m) => m.rutas),
   ```

3. El título de la sección ya sale en el encabezado: no lo repitas en la pantalla.
4. Usa los componentes de `shared/ui`. Hay un ejemplo de cada uno en `/desarrollo`.

## Pendiente

- Formulario de ingreso: `/ingresar` es una página provisional.
- Nombre y rol del usuario en el menú: `simap-core` todavía no los entrega.