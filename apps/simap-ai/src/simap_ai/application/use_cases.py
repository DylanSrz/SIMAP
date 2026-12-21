"""Casos de uso del microservicio simap-ai."""

from simap_ai.application.ports import PuertoInferencia
from simap_ai.domain.models import (
    PROMPT_PRUEBA_PREDETERMINADO,
    EstadoServicio,
    RespuestaInferencia,
    SolicitudInferencia,
)

NOMBRE_SERVICIO = "simap-ai"
SYSTEM_PROMPT_PRUEBA = (
    "Eres el servicio de IA de SIMAP para mantenimiento de motores eléctricos. "
    "Responde de forma breve y clara en español."
)


class ConsultarSaludServicio:
    """Informa si simap-ai está arriba, qué modelo está configurado y si el proveedor responde."""

    def __init__(self, puerto_inferencia: PuertoInferencia) -> None:
        self._puerto_inferencia = puerto_inferencia

    def ejecutar(self) -> EstadoServicio:
        disponible = self._puerto_inferencia.verificar_disponibilidad()
        return EstadoServicio(
            estado="UP",
            servicio=NOMBRE_SERVICIO,
            proveedor=self._puerto_inferencia.nombre_proveedor,
            modelo=self._puerto_inferencia.obtener_modelo_configurado(),
            proveedor_disponible=disponible,
        )


class EjecutarPruebaInferencia:
    """Ejecuta una consulta de verificación contra el modelo cargado en el proveedor."""

    def __init__(self, puerto_inferencia: PuertoInferencia) -> None:
        self._puerto_inferencia = puerto_inferencia

    def ejecutar(self, prompt: str | None = None) -> RespuestaInferencia:
        texto_prompt = PROMPT_PRUEBA_PREDETERMINADO if prompt is None else prompt
        solicitud = SolicitudInferencia(
            prompt=texto_prompt,
            sistema=SYSTEM_PROMPT_PRUEBA,
            temperatura=0.1,
            max_tokens=128,
        )
        return self._puerto_inferencia.generar_respuesta(solicitud)
