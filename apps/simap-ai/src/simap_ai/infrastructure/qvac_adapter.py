"""Adaptador de salida para QVAC mediante su API HTTP compatible con OpenAI."""

import logging
import time
from typing import Any

import httpx

from simap_ai.domain.exceptions import (
    ProveedorInferenciaError,
    ProveedorNoDisponibleError,
)
from simap_ai.domain.models import RespuestaInferencia, SolicitudInferencia, UsoTokens

logger = logging.getLogger(__name__)


class AdaptadorQvacOpenAI:
    """Implementa PuertoInferencia contra un servidor QVAC compatible con OpenAI."""

    def __init__(
        self,
        base_url: str,
        modelo: str,
        api_key: str = "",
        timeout_segundos: float = 30.0,
        health_timeout_segundos: float = 1.5,
        transport: httpx.BaseTransport | None = None,
    ) -> None:
        if not base_url.strip():
            raise ValueError("base_url de QVAC no puede estar vacío.")
        if not modelo.strip():
            raise ValueError("El modelo de QVAC no puede estar vacío.")

        self._base_url = base_url.strip().rstrip("/")
        self._modelo = modelo.strip()
        self._api_key = api_key.strip()
        self._timeout_segundos = timeout_segundos
        self._health_timeout_segundos = health_timeout_segundos
        self._transport = transport

    @property
    def nombre_proveedor(self) -> str:
        return "qvac"

    def obtener_modelo_configurado(self) -> str:
        return self._modelo

    def _headers(self) -> dict[str, str]:
        headers = {"Content-Type": "application/json"}
        if self._api_key:
            headers["Authorization"] = f"Bearer {self._api_key}"
        return headers

    def _crear_cliente(self, timeout_segundos: float) -> httpx.Client:
        return httpx.Client(
            base_url=self._base_url,
            headers=self._headers(),
            timeout=timeout_segundos,
            transport=self._transport,
        )

    def verificar_disponibilidad(self) -> bool:
        try:
            with self._crear_cliente(self._health_timeout_segundos) as cliente:
                respuesta = cliente.get("/models")
                return respuesta.status_code == 200
        except httpx.HTTPError:
            return False

    def generar_respuesta(self, solicitud: SolicitudInferencia) -> RespuestaInferencia:
        mensajes: list[dict[str, str]] = []
        if solicitud.sistema:
            mensajes.append({"role": "system", "content": solicitud.sistema})
        mensajes.append({"role": "user", "content": solicitud.prompt})

        payload = {
            "model": self._modelo,
            "messages": mensajes,
            "temperature": solicitud.temperatura,
            "max_tokens": solicitud.max_tokens,
        }

        inicio = time.perf_counter()
        try:
            with self._crear_cliente(self._timeout_segundos) as cliente:
                respuesta = cliente.post("/chat/completions", json=payload)
        except httpx.TimeoutException as exc:
            raise ProveedorNoDisponibleError(
                f"Tiempo de espera agotado al consultar QVAC ({self._timeout_segundos}s)."
            ) from exc
        except httpx.RequestError as exc:
            logger.warning(
                "No fue posible conectar con el servidor QVAC en %s: %s",
                self._base_url,
                exc,
            )
            raise ProveedorNoDisponibleError(
                "No fue posible conectar con el servidor QVAC."
            ) from exc

        latencia_ms = int((time.perf_counter() - inicio) * 1000)

        if respuesta.status_code >= 500:
            raise ProveedorNoDisponibleError(
                f"QVAC respondió con error de servidor ({respuesta.status_code})."
            )
        if respuesta.status_code >= 400:
            raise ProveedorInferenciaError(
                f"QVAC rechazó la solicitud ({respuesta.status_code})."
            )

        try:
            cuerpo = respuesta.json()
        except ValueError as exc:
            raise ProveedorInferenciaError("QVAC devolvió una respuesta que no es JSON.") from exc

        if not isinstance(cuerpo, dict):
            raise ProveedorInferenciaError("La respuesta de QVAC no es un objeto JSON válido.")

        return self._mapear_respuesta(cuerpo, latencia_ms)

    def _mapear_respuesta(
        self, cuerpo: dict[str, Any], latencia_ms: int
    ) -> RespuestaInferencia:
        choices = cuerpo.get("choices")
        if not isinstance(choices, list) or not choices:
            raise ProveedorInferenciaError("La respuesta de QVAC no incluye 'choices'.")

        primer_choice = choices[0]
        mensaje = primer_choice.get("message") if isinstance(primer_choice, dict) else None
        contenido = mensaje.get("content") if isinstance(mensaje, dict) else None
        if not isinstance(contenido, str) or not contenido.strip():
            raise ProveedorInferenciaError(
                "La respuesta de QVAC no incluye contenido textual válido."
            )

        modelo_respuesta = cuerpo.get("model")
        modelo = (
            modelo_respuesta.strip()
            if isinstance(modelo_respuesta, str) and modelo_respuesta.strip()
            else self._modelo
        )

        uso_crudo = cuerpo.get("usage")
        uso = self._mapear_uso_tokens(uso_crudo)

        return RespuestaInferencia(
            modelo=modelo,
            contenido=contenido.strip(),
            latencia_ms=latencia_ms,
            uso=uso,
        )

    @classmethod
    def _mapear_uso_tokens(cls, uso_crudo: Any) -> UsoTokens:
        if not isinstance(uso_crudo, dict):
            return UsoTokens()
        prompt_tokens = cls._leer_entero_no_negativo(uso_crudo, "prompt_tokens", 0)
        completion_tokens = cls._leer_entero_no_negativo(uso_crudo, "completion_tokens", 0)
        total_tokens = cls._leer_entero_no_negativo(
            uso_crudo, "total_tokens", prompt_tokens + completion_tokens
        )
        return UsoTokens(
            prompt_tokens=prompt_tokens,
            completion_tokens=completion_tokens,
            total_tokens=total_tokens,
        )

    @staticmethod
    def _leer_entero_no_negativo(datos: dict[str, Any], clave: str, defecto: int) -> int:
        valor = datos.get(clave)
        if valor is None:
            return defecto
        if isinstance(valor, bool) or not isinstance(valor, int):
            raise ProveedorInferenciaError(
                f"El campo '{clave}' en 'usage' de QVAC no es un entero válido."
            )
        return max(valor, 0)
