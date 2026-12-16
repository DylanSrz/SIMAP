# web

Frontend responsive de SIMAP: administración y supervisión en PC; técnico y operador en celular o tablet. Incluye el escaneo de QR y la grabación de notas de voz.

## Stack (ADR 0006)

- Angular con TypeScript estricto
- Tailwind CSS con los colores de la identidad visual como tokens
- Despliegue en AWS Amplify Hosting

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

El logotipo tiene versiones para fondo claro (documentos) y oscuro (paneles de monitoreo); no se le agregan sombras ni contornos.

Responsable: Jesús Lucena.
