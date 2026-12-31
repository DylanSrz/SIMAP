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
| Tractian | Tarjetas de activos con filtros | Información del activo y solicitudes de mantenimiento | Sensor Smart Trac con diagnóstico por IA, cuatro niveles de condición y transcripción de notas de voz; su App Store muestra un asistente que recibe audio |
| Limble | Inicio con accesos directos y menú inferior | Dos códigos: solicitar o ver el activo | Sensores con alertas por umbral; IA para crear preventivos y planear recursos |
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
- **Órdenes creadas por un sensor (UpKeep y Tractian).** El sensor Smart Trac de Tractian detecta anomalías y su IA genera una alerta con diagnóstico (Insight). La falla se registra cuando una persona revisa esa alerta, pero Tractian también ofrece crear órdenes automáticas con los datos del sensor. En SIMAP el semáforo alerta y el supervisor decide si crea la orden ([ADR 0007](../adr/0007-descarta-auditor-mqtt-y-ordenes-predictivas.md)).
- **Un menú con todos los módulos (Fracttal).** Cada persona ve solo lo que sus permisos le permiten usar.
- **Costos y modo sin conexión.** Están fuera del MVP.

## Ideas para el pitch

La voz, el QR y la IA no son exclusivos de SIMAP: UpKeep, Tractian y MaintainX ya usan notas de voz. Lo que defendemos es la combinación:

- Enfoque en motores eléctricos de plantas pequeñas y medianas.
- Nota de voz convertida en un reporte que el operador confirma.
- Asistente con modelos en nuestra propia infraestructura. Recibe solo la pregunta, los datos de la máquina y los índices de sus manuales, nunca el PDF completo. Citar la fuente no es el diferencial, porque MaintainX ya lo hace.
- Semáforo calculado con una fórmula que se puede explicar.

## Por decidir con el equipo

- [ ] ¿Mostramos «Sin lecturas» cuando un sensor se desconecta?
- [ ] ¿Cada área toma el color de su máquina más crítica?

## Fuentes

Páginas públicas consultadas el 30 y el 31 de diciembre de 2026. De MaintainX también se revisó una cuenta de prueba. Las capturas de MaintainX, UpKeep y Tractian están en la página de Notion del proyecto; Fracttal y Limble se analizaron por su documentación.

- MaintainX: [app móvil](https://help.getmaintainx.com/getting-started-new-users/mobile-app-overview), [solicitudes](https://www.getmaintainx.com/use-cases/work-request-management) y [asistente y notas de voz](https://help.getmaintainx.com/ask-your-asset)
- Fracttal One: [app móvil](https://help.fracttal.com/hc/en-us/articles/35104620484621-Introduction-to-Fracttal-One-Mobile) y [QR público](https://help.fracttal.com/hc/en-us/articles/25066708725517-Public-QR-Configuration)
- Tractian: [plataforma](https://faq.tractian.com/en/articles/9186461-platform-overview), [estados de los activos](https://faq.tractian.com/en/articles/10513994-asset-status-change-logic),[diagnóstico automático](https://tractian.com/en/blog/tractian-fault-auto-diagnosis), [revisión de Insights](https://faq.tractian.com/en/articles/10508925-insight-checking), [órdenes automáticas](https://tractian.com/en/solutions/work-order), [información del activo con QR](https://tractian.com/en/asset-management), [caso de los 800 códigos QR](https://tractian.com/en/blog/how-inter-uses-qr-codes), [transcripción de notas de voz](https://releases.tractian.com/en/ai-transcription-for-voice-notes) y [App Store](https://apps.apple.com/us/app/tractian/id1590498655)
- Limble: [app móvil](https://help.limblecmms.com/en/articles/11698403-using-the-new-limble-mobile-app), [códigos QR](https://help.limblecmms.com/en/articles/3637230-qr-code-overview), [mantenimiento predictivo](https://limblecmms.com/predictive-maintenance-software.php) e [IA para preventivos y recursos](https://limblecmms.com/blog/summer-release)
- UpKeep: [app móvil](https://upkeep.com/product/mobile-cmms/) y [App Store](https://apps.apple.com/us/app/upkeep-work-order-maintenance/id921799415)
