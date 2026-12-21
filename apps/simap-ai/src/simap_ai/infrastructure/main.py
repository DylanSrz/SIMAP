"""Punto de entrada ASGI para uvicorn (`simap_ai.infrastructure.main:app`)."""

from simap_ai.infrastructure.api import crear_aplicacion
from simap_ai.infrastructure.config import ConfiguracionAplicacion
from simap_ai.infrastructure.qvac_adapter import AdaptadorQvacOpenAI


def construir_app():
    configuracion = ConfiguracionAplicacion.desde_entorno()
    adaptador_qvac = AdaptadorQvacOpenAI(
        base_url=configuracion.qvac_base_url,
        modelo=configuracion.qvac_llm_model,
        api_key=configuracion.qvac_api_key,
        timeout_segundos=configuracion.qvac_timeout_segundos,
        health_timeout_segundos=configuracion.qvac_health_timeout_segundos,
    )
    return crear_aplicacion(puerto_inferencia=adaptador_qvac, configuracion=configuracion)


app = construir_app()
