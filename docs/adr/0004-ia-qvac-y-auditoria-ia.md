# ADR 0004: Servicio de IA con QVAC y servicio auditor de IA con Promptfoo y Langfuse

- Estado: aceptada
- Fecha: 2026-12-15
- Relacionada con: [ADR 0003](0003-arquitectura-microservicios.md)

## Contexto

En el diseño inicial, las capacidades de IA (conversión de notas de voz a reportes estructurados, dictado de informes de cierre y asistente del técnico sobre índices de manuales) vivían dentro de `simap-core` usando Spring AI con proveedores externos (Gemini/OpenAI). Con el paso a microservicios ([ADR 0003](0003-arquitectura-microservicios.md)), el equipo necesita:

1. Desacoplar completamente la capa de inferencia de IA del backend core.
2. Controlar costos, privacidad de datos industriales y dependencia de APIs externas mediante un entorno de ejecución propio.
3. Garantizar calidad, trazabilidad, control de alucinaciones y auditoría formal de las salidas de IA, ya que las reglas de negocio exigen registrar consumo, latencia y validar que la IA nunca ejecute acciones autónomas sin confirmación humana.

## Decisión

Separar la capa de inteligencia artificial en **dos microservicios especializados**:

### 1. Servicio de IA con QVAC

- Centraliza toda la inferencia y procesamiento de IA de SIMAP usando **QVAC** (framework/SDK open-source *local-first* con interfaz compatible con OpenAI y soporte multimodal/LLM).
- Expone contratos internos bien definidos para los flujos del producto:
  - Transcripción y estructuración de notas de voz (reporte de anomalías e informe de cierre) con salida JSON validada por esquema.
  - Asistente técnico basado únicamente en los datos de la máquina y los índices de sus manuales (tema → página), sin procesar PDFs completos.
- Aplica límites de uso por usuario, timeouts y respuestas de respaldo cuando la inferencia falla.

### 2. Servicio auditor de IA con Promptfoo y Langfuse

- Opera de forma desacoplada del servicio de inferencia para auditar calidad, seguridad y comportamiento de la IA en dos momentos:
  - **Evaluación previa y continua (Promptfoo):** suites automatizadas de pruebas de prompts, verificación de esquemas JSON, detección de regresiones, alucinaciones y pruebas de seguridad (*red teaming*) integrables en desarrollo y CI/CD.
  - **Observabilidad y auditoría en ejecución (Langfuse):** captura de trazas por interacción, versión de prompt, modelo utilizado, latencia, conteo de tokens, errores y evaluaciones humanas (*human-in-the-loop*) para auditar cada respuesta entregada a operadores y técnicos.

## Consecuencias

- **Positivas:**
  - `simap-core` deja de depender de SDKs de IA (se retira el acoplamiento con Spring AI) y se comunica con el servicio de IA mediante puertos/contratos claros.
  - Mayor control y privacidad sobre los datos de planta al poder ejecutar modelos con QVAC sin depender rígidamente de un único proveedor en la nube.
  - Trazabilidad completa y evidencia auditable de la calidad de la IA (clave para entornos industriales y para la sustentación técnica del proyecto).
- **Compromisos a gestionar:**
  - QVAC requiere dimensionar adecuadamente los recursos de cómputo (CPU/RAM o GPU según el modelo elegido) en desarrollo y en el entorno de despliegue.
  - Se debe mantener instrumentada la comunicación entre el servicio de IA y Langfuse, además de conservar actualizados los datasets de evaluación en Promptfoo.
