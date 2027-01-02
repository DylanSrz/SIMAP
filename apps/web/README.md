# web

Frontend responsive de SIMAP: administración y supervisión en PC; técnico y operador en celular o tablet. Incluye el escaneo de QR y la grabación de notas de voz.

## Stack (ADR 0006)

- Angular 22.3 con TypeScript 6 estricto
- Tailwind CSS 4.3 con los colores de la identidad visual como tokens
- Tipografía Montserrat (OFL) e iconos de Boxicons (MIT), incluidos en el repositorio
- Tailwind CSS con los colores de la identidad visual como tokens
- Despliegue en AWS Amplify Hosting

## Cómo ejecutarlo

Necesitas Node.js 24.15 o posterior de la rama 24.

```bash
cd apps/web
npm ci
npm start          # http://localhost:4200
```

| Comando | Para qué |
| --- | --- |
| `npm start` | Servidor de desarrollo |
| `npm run build` | Compilación de producción en `dist/` |
| `npm test` | Pruebas en modo observador |
| `npm run test:ci` | Pruebas una sola vez, como en el CI |
| `npm run format` | Da formato al código. Ejecútalo antes de cada commit |

En desarrollo, `proxy.conf.json` envía `/api` a `simap-core` en `http://localhost:8080`.

### Ver la aplicación sin backend

Abre http://localhost:4200/desarrollo. Muestra los componentes base y permite entrar con los permisos iniciales de cada rol. La sesión se pierde al recargar. Esta página no existe en la compilación de producción.

### Variables de entorno

No se usa `.env`: Angular no lo lee. Las rutas de la API están en `src/environments/`. Todo lo que hay ahí es público, así que nunca lleva secretos.

## Documentación

- [Arquitectura](docs/arquitectura.md): carpetas, dependencias, sesión, permisos y cómo agregar una pantalla.

## Identidad visual

El manual de identidad y los diseños están en Figma, sección "Identidad visual y diseño de interfaz (UI)", y el PDF se compartió en Slack #frontend el 15 de diciembre.

| Color | HEX | Uso sugerido |
| --- | --- | --- |
| Blanco puro | `#FFFFFF` | Fondos claros |
| Azul eléctrico | `#2E5AF7` | Color primario, acciones |
| Azul profundo | `#203DA8` | Primario oscuro |
| Azul noche | `#0B1A5C` | Fondos y textos oscuros |
| Negro carbón | `#0B0F14` | Modo oscuro |
| Verde éxito | `#16A34A` | Semáforo verde, confirmaciones |
| Naranja advertencia | `#FFA600` | Semáforo amarillo, avisos |
| Rojo alerta | `#DC2626` | Semáforo rojo, errores |
| Azul información | `#2563EB` | Mensajes informativos |
| Gris neutro | `#64748B` | Textos secundarios y bordes |

Los colores son tokens en `src/styles.css` (`bg-primario`, `text-noche`, `border-alerta`). La paleta propia de Tailwind está desactivada. El verde y el naranja no contrastan lo suficiente como texto sobre blanco: úsalos en iconos, bordes y fondos.

El logotipo tiene versiones para fondo claro (documentos) y oscuro (paneles de monitoreo); no se le agregan sombras ni contornos.

Responsable: Jesús Lucena.
