# Investigación de plataformas similares

- Issue: [#72](https://github.com/DylanSrz/SIMAP/issues/72)
- Responsable: Jesús Lucena (@JesusLucena-png)
- Fecha: 30 de diciembre de 2026
- Capturas y PDF: [página de Notion](https://app.notion.com/p/Plataformas-similares-a-SIMAP-4467a853601f80cb9bbee82ac7220142?source=copy_link)

Se revisaron MaintainX, Fracttal One, Tractian, Limble y UpKeep. Comparten una idea: escanear la máquina, ver su información y atender el trabajo desde el celular. SIMAP toma esa rapidez, pero exige sesión iniciada en el QR y deja cada decisión en manos de una persona.

## Comparación

| Plataforma | Navegación | Qué abre el QR | IA o monitoreo |
| --- | --- | --- | --- |
| MaintainX | Barra inferior en celular y menú lateral por grupos en la web | Activo o portal de solicitudes | Asistente que cita sus fuentes |
| Fracttal One | Panel, menú lateral y acciones rápidas | Portal público con historial y solicitudes | Asistente para dudas sobre la plataforma |
| Tractian | Tarjetas de activos con filtros | No aparece en las páginas revisadas | Sensores, cuatro niveles de condición y asistente por voz |
| Limble | Inicio con accesos directos y menú inferior | Dos códigos: solicitar o ver el activo | No se revisó |
| UpKeep | Inicio con escáner y órdenes por estado | Ficha completa del activo | Órdenes por voz y consultas del historial |

## Qué adoptamos

| Patrón | Referencia | Cómo queda en SIMAP | Issue |
| --- | --- | --- | --- |
| Barra inferior corta en celular | MaintainX, Limble | Máximo 5 entradas según los permisos; menú lateral en escritorio | #74 |
| Escanear como acción principal | UpKeep, Limble | Botón «Escanear QR» visible en el inicio | #74, #79 |
| Reporte en pocos pasos | UpKeep | Hablar o escribir, revisar el borrador y confirmar | #79 |
| Órdenes separadas por estado | MaintainX, UpKeep | Pestañas por estado y filtros | #78 |
| Ficha única de la máquina | UpKeep | Semáforo, lecturas, manuales, historial y órdenes en un solo lugar | #80 |
| Estado con texto, no solo color | Tractian | «38 · Rojo» | #80 |
| Respuestas con fuente | MaintainX | Documento y página en cada respuesta | #82 |

## Qué evitamos

- **QR público sin cuenta (Fracttal).** En SIMAP el QR exige sesión iniciada (regla 10).
- **Dos códigos por máquina (Limble).** Usamos uno solo; los permisos deciden si abre el reporte o la ficha.
- **Órdenes creadas por un sensor (UpKeep).** El semáforo alerta y el supervisor decide ([ADR 0007](../adr/0007-descarta-auditor-mqtt-y-ordenes-predictivas.md)).
- **IA que registra fallas por su cuenta (Tractian).** En SIMAP nada tiene efecto hasta que una persona lo confirma (regla 12).
- **Un menú con todos los módulos (Fracttal).** Cada persona ve solo lo que sus permisos le permiten usar.
- **Costos y modo sin conexión.** Están fuera del MVP.

## Ideas para el pitch

La voz, el QR y la IA no son exclusivos de SIMAP: UpKeep, Tractian y MaintainX ya usan notas de voz. Lo que defendemos es la combinación:

- Enfoque en motores eléctricos de plantas pequeñas y medianas.
- Nota de voz convertida en un reporte que el operador confirma.
- Asistente que indica la página exacta del manual.
- Modelos de IA en nuestra propia infraestructura.
- Semáforo calculado con una fórmula que se puede explicar.

## Por decidir con el equipo

- [ ] ¿Mostramos «Sin lecturas» cuando un sensor se desconecta?
- [ ] ¿Cada área toma el color de su máquina más crítica?

## Fuentes

Páginas públicas consultadas el 30 de diciembre de 2026. De MaintainX también se revisó una cuenta de prueba. Las capturas de MaintainX, UpKeep y Tractian están en la página de Notion del proyecto; Fracttal y Limble se analizaron por su documentación.

- MaintainX: [app móvil](https://help.getmaintainx.com/getting-started-new-users/mobile-app-overview), [solicitudes](https://www.getmaintainx.com/use-cases/work-request-management), [asistente](https://help.getmaintainx.com/ask-your-asset) y [notas de voz](https://intercom.help/maintainx/en/articles/8510395-ai-powered-voice-memos)
- Fracttal One: [app móvil](https://help.fracttal.com/hc/en-us/articles/35104620484621-Introduction-to-Fracttal-One-Mobile) y [QR público](https://help.fracttal.com/hc/fr/article_attachments/27882013774989)
- Tractian: [plataforma](https://faq.tractian.com/en/articles/9186461-platform-overview), [estados de los activos](https://faq.tractian.com/en/articles/10513994-asset-status-change-logic) y [App Store](https://apps.apple.com/us/app/tractian/id1590498655)
- Limble: [app móvil](https://help.limblecmms.com/en/articles/11698403-using-the-new-limble-mobile-app) y [códigos QR](https://help.limblecmms.com/en/articles/3637230-qr-code-overview)
- UpKeep: [app móvil](https://upkeep.com/product/mobile-cmms/) y [App Store](https://apps.apple.com/us/app/upkeep-work-order-maintenance/id921799415)