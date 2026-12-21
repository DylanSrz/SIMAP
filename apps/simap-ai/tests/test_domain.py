"""Pruebas unitarias de la capa de dominio puro."""

import pytest

from simap_ai.domain.exceptions import SolicitudInvalidaError
from simap_ai.domain.models import (
    LONGITUD_MAXIMA_PROMPT,
    RespuestaInferencia,
    SolicitudInferencia,
    UsoTokens,
)


def test_solicitud_recorta_espacios_y_conserva_valores_validos() -> None:
    solicitud = SolicitudInferencia(
        prompt="  Vibración alta en motor MOT-01  ",
        sistema="  Asistente SIMAP  ",
        temperatura=0.2,
        max_tokens=128,
    )

    assert solicitud.prompt == "Vibración alta en motor MOT-01"
    assert solicitud.sistema == "Asistente SIMAP"


def test_solicitud_rechaza_prompt_vacio() -> None:
    with pytest.raises(SolicitudInvalidaError, match="vacío"):
        SolicitudInferencia(prompt="   ")


def test_solicitud_rechaza_prompt_que_excede_limite() -> None:
    with pytest.raises(SolicitudInvalidaError, match="máximo"):
        SolicitudInferencia(prompt="a" * (LONGITUD_MAXIMA_PROMPT + 1))


@pytest.mark.parametrize("temperatura", [-0.1, 2.1])
def test_solicitud_rechaza_temperatura_fuera_de_rango(temperatura: float) -> None:
    with pytest.raises(SolicitudInvalidaError, match="temperatura"):
        SolicitudInferencia(prompt="Hola", temperatura=temperatura)


def test_solicitud_rechaza_max_tokens_no_positivo() -> None:
    with pytest.raises(SolicitudInvalidaError, match="max_tokens"):
        SolicitudInferencia(prompt="Hola", max_tokens=0)


def test_uso_tokens_rechaza_valores_negativos() -> None:
    with pytest.raises(SolicitudInvalidaError, match="negativo"):
        UsoTokens(prompt_tokens=-1, completion_tokens=0, total_tokens=0)


def test_respuesta_inferencia_rechaza_contenido_vacio() -> None:
    with pytest.raises(SolicitudInvalidaError, match="respuesta"):
        RespuestaInferencia(modelo="qwen2.5", contenido="   ", latencia_ms=10, uso=UsoTokens())
