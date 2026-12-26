"""Pruebas unitarias de los casos de uso usando un puerto en memoria."""

import pytest

from simap_ai.application.use_cases import ConsultarSaludServicio, EjecutarPruebaInferencia
from simap_ai.domain.exceptions import ProveedorNoDisponibleError, SolicitudInvalidaError
from simap_ai.domain.models import (
    PROMPT_PRUEBA_PREDETERMINADO,
    RespuestaInferencia,
    SolicitudInferencia,
    UsoTokens,
)


class PuertoInferenciaFalso:
    """Doble en memoria de PuertoInferencia para pruebas aisladas sin red."""

    def __init__(
        self,
        modelo: str = "qwen2.5-3b-instruct",
        disponible: bool = True,
        error: Exception | None = None,
    ) -> None:
        self._modelo = modelo
        self._disponible = disponible
        self._error = error
        self.ultima_solicitud: SolicitudInferencia | None = None

    @property
    def nombre_proveedor(self) -> str:
        return "qvac"

    def obtener_modelo_configurado(self) -> str:
        return self._modelo

    def verificar_disponibilidad(self) -> bool:
        return self._disponible

    def generar_respuesta(self, solicitud: SolicitudInferencia) -> RespuestaInferencia:
        self.ultima_solicitud = solicitud
        if self._error is not None:
            raise self._error
        return RespuestaInferencia(
            modelo=self._modelo,
            contenido="OK",
            latencia_ms=42,
            uso=UsoTokens(prompt_tokens=15, completion_tokens=2, total_tokens=17),
        )


def test_consultar_salud_devuelve_estado_up_y_modelo_configurado() -> None:
    puerto = PuertoInferenciaFalso(modelo="llama-3.2-3b-instruct", disponible=True)
    caso_uso = ConsultarSaludServicio(puerto)

    resultado = caso_uso.ejecutar()

    assert resultado.estado == "UP"
    assert resultado.servicio == "simap-ai"
    assert resultado.proveedor == "qvac"
    assert resultado.modelo == "llama-3.2-3b-instruct"
    assert resultado.proveedor_disponible is True


def test_consultar_salud_reporta_proveedor_no_disponible_sin_fallar() -> None:
    puerto = PuertoInferenciaFalso(disponible=False)
    caso_uso = ConsultarSaludServicio(puerto)

    resultado = caso_uso.ejecutar()

    assert resultado.estado == "UP"
    assert resultado.proveedor_disponible is False


def test_ejecutar_prueba_usa_prompt_predeterminado_si_no_se_envia() -> None:
    puerto = PuertoInferenciaFalso(modelo="qwen2.5-3b-instruct")
    caso_uso = EjecutarPruebaInferencia(puerto)

    respuesta = caso_uso.ejecutar()

    assert respuesta.modelo == "qwen2.5-3b-instruct"
    assert respuesta.contenido == "OK"
    assert puerto.ultima_solicitud is not None
    assert puerto.ultima_solicitud.prompt == PROMPT_PRUEBA_PREDETERMINADO
    assert puerto.ultima_solicitud.sistema is not None


def test_ejecutar_prueba_envia_prompt_personalizado() -> None:
    puerto = PuertoInferenciaFalso()
    caso_uso = EjecutarPruebaInferencia(puerto)

    caso_uso.ejecutar(prompt="Verifica respuesta del modelo para motor trifásico")

    assert puerto.ultima_solicitud is not None
    assert puerto.ultima_solicitud.prompt == "Verifica respuesta del modelo para motor trifásico"


def test_ejecutar_prueba_rechaza_prompt_en_blanco() -> None:
    puerto = PuertoInferenciaFalso()
    caso_uso = EjecutarPruebaInferencia(puerto)

    with pytest.raises(SolicitudInvalidaError):
        caso_uso.ejecutar(prompt="   ")


def test_ejecutar_prueba_propaga_error_de_disponibilidad() -> None:
    puerto = PuertoInferenciaFalso(error=ProveedorNoDisponibleError("QVAC apagado"))
    caso_uso = EjecutarPruebaInferencia(puerto)

    with pytest.raises(ProveedorNoDisponibleError, match="QVAC apagado"):
        caso_uso.ejecutar()
