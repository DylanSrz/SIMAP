"""Configuración de simap-ai cargada desde variables de entorno."""

import os
from dataclasses import dataclass

ENTORNO_DEFECTO = "dev"
ENTORNOS_PERMITIDOS = frozenset({"dev", "prod"})
QVAC_BASE_URL_DEFECTO = "http://localhost:11434/v1"
QVAC_API_KEY_DEFECTO = "local-qvac"
QVAC_LLM_MODEL_DEFECTO = "qwen2.5-3b-instruct"
QVAC_TIMEOUT_DEFECTO = 30.0
QVAC_HEALTH_TIMEOUT_DEFECTO = 1.5


def _leer_entorno() -> str:
    entorno = (os.getenv("SIMAP_AI_ENV") or ENTORNO_DEFECTO).strip().lower()
    if entorno not in ENTORNOS_PERMITIDOS:
        permitidos = ", ".join(sorted(ENTORNOS_PERMITIDOS))
        raise ValueError(
            f"La variable SIMAP_AI_ENV='{entorno}' no es válida. Valores permitidos: {permitidos}."
        )
    return entorno


def _leer_float_positivo(nombre: str, defecto: float) -> float:
    valor_crudo = os.getenv(nombre)
    if valor_crudo is None or not valor_crudo.strip():
        return defecto
    try:
        valor = float(valor_crudo)
    except ValueError as exc:
        raise ValueError(f"La variable {nombre} debe ser un número válido.") from exc
    if valor <= 0:
        raise ValueError(f"La variable {nombre} debe ser mayor a cero.")
    return valor


@dataclass(frozen=True, slots=True)
class ConfiguracionAplicacion:
    """Parámetros de ejecución y conexión hacia QVAC."""

    entorno: str
    qvac_base_url: str
    qvac_api_key: str
    qvac_llm_model: str
    qvac_timeout_segundos: float
    qvac_health_timeout_segundos: float

    @property
    def es_produccion(self) -> bool:
        return self.entorno.lower() == "prod"

    @classmethod
    def desde_entorno(cls) -> "ConfiguracionAplicacion":
        entorno = _leer_entorno()
        base_url = (
            os.getenv("QVAC_BASE_URL", QVAC_BASE_URL_DEFECTO).strip() or QVAC_BASE_URL_DEFECTO
        ).rstrip("/")
        api_key = os.getenv("QVAC_API_KEY", QVAC_API_KEY_DEFECTO).strip()
        modelo = (
            os.getenv("QVAC_LLM_MODEL", QVAC_LLM_MODEL_DEFECTO).strip() or QVAC_LLM_MODEL_DEFECTO
        )
        timeout = _leer_float_positivo("QVAC_TIMEOUT_SECONDS", QVAC_TIMEOUT_DEFECTO)
        health_timeout = _leer_float_positivo(
            "QVAC_HEALTH_TIMEOUT_SECONDS", QVAC_HEALTH_TIMEOUT_DEFECTO
        )

        return cls(
            entorno=entorno,
            qvac_base_url=base_url,
            qvac_api_key=api_key,
            qvac_llm_model=modelo,
            qvac_timeout_segundos=timeout,
            qvac_health_timeout_segundos=health_timeout,
        )
