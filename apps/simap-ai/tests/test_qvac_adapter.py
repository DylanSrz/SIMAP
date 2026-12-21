"""Pruebas del adaptador QVAC (API compatible con OpenAI) y su configuración."""

import json

import httpx
import pytest

from simap_ai.domain.exceptions import (
    ProveedorInferenciaError,
    ProveedorNoDisponibleError,
)
from simap_ai.domain.models import SolicitudInferencia
from simap_ai.infrastructure.config import ConfiguracionAplicacion
from simap_ai.infrastructure.qvac_adapter import AdaptadorQvacOpenAI


def test_adaptador_envia_modelo_configurado_y_mapea_respuesta_openai() -> None:
    capturado: dict[str, object] = {}

    def handler(request: httpx.Request) -> httpx.Response:
        capturado["url"] = str(request.url)
        capturado["auth"] = request.headers.get("Authorization")
        capturado["body"] = json.loads(request.content.decode("utf-8"))
        return httpx.Response(
            200,
            json={
                "model": "qwen2.5-3b-instruct",
                "choices": [{"message": {"role": "assistant", "content": "OK desde QVAC"}}],
                "usage": {
                    "prompt_tokens": 20,
                    "completion_tokens": 5,
                    "total_tokens": 25,
                },
            },
        )

    adaptador = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11435/v1",
        modelo="qwen2.5-3b-instruct",
        api_key="clave-prueba",
        transport=httpx.MockTransport(handler),
    )

    resultado = adaptador.generar_respuesta(
        SolicitudInferencia(prompt="Hola", sistema="Sistema SIMAP")
    )

    assert capturado["url"] == "http://qvac.local:11435/v1/chat/completions"
    assert capturado["auth"] == "Bearer clave-prueba"
    assert capturado["body"]["model"] == "qwen2.5-3b-instruct"  # type: ignore[index]
    assert resultado.modelo == "qwen2.5-3b-instruct"
    assert resultado.contenido == "OK desde QVAC"
    assert resultado.uso.total_tokens == 25
    assert resultado.latencia_ms >= 0


def test_adaptador_verifica_disponibilidad_por_endpoint_models() -> None:
    transport_ok = httpx.MockTransport(lambda _: httpx.Response(200, json={"data": []}))
    adaptador_ok = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11435/v1",
        modelo="qwen2.5-3b-instruct",
        transport=transport_ok,
    )
    assert adaptador_ok.verificar_disponibilidad() is True

    def fallar_conexion(request: httpx.Request) -> httpx.Response:
        raise httpx.ConnectError("sin conexión", request=request)

    adaptador_caido = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11435/v1",
        modelo="qwen2.5-3b-instruct",
        transport=httpx.MockTransport(fallar_conexion),
    )
    assert adaptador_caido.verificar_disponibilidad() is False


def test_adaptador_traduce_timeout_a_proveedor_no_disponible() -> None:
    def provocar_timeout(request: httpx.Request) -> httpx.Response:
        raise httpx.ReadTimeout("timeout", request=request)

    adaptador = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11435/v1",
        modelo="qwen2.5-3b-instruct",
        timeout_segundos=5.0,
        transport=httpx.MockTransport(provocar_timeout),
    )

    with pytest.raises(ProveedorNoDisponibleError, match="Tiempo de espera"):
        adaptador.generar_respuesta(SolicitudInferencia(prompt="Prueba"))


def test_adaptador_traduce_error_500_a_proveedor_no_disponible() -> None:
    adaptador = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11435/v1",
        modelo="qwen2.5-3b-instruct",
        transport=httpx.MockTransport(lambda _: httpx.Response(503, text="overloaded")),
    )

    with pytest.raises(ProveedorNoDisponibleError, match="503"):
        adaptador.generar_respuesta(SolicitudInferencia(prompt="Prueba"))


def test_adaptador_traduce_respuesta_invalida_a_proveedor_error() -> None:
    adaptador = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11434/v1",
        modelo="qwen2.5-3b-instruct",
        transport=httpx.MockTransport(lambda _: httpx.Response(200, json={"choices": []})),
    )

    with pytest.raises(ProveedorInferenciaError, match="choices"):
        adaptador.generar_respuesta(SolicitudInferencia(prompt="Prueba"))


def test_adaptador_traduce_error_4xx_a_proveedor_error() -> None:
    adaptador = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11434/v1",
        modelo="qwen2.5-3b-instruct",
        transport=httpx.MockTransport(lambda _: httpx.Response(404, text="model not found")),
    )

    with pytest.raises(ProveedorInferenciaError, match="404"):
        adaptador.generar_respuesta(SolicitudInferencia(prompt="Prueba"))


def test_adaptador_traduce_respuesta_no_json_a_proveedor_error() -> None:
    adaptador = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11434/v1",
        modelo="qwen2.5-3b-instruct",
        transport=httpx.MockTransport(lambda _: httpx.Response(200, text="no es json")),
    )

    with pytest.raises(ProveedorInferenciaError, match="no es JSON"):
        adaptador.generar_respuesta(SolicitudInferencia(prompt="Prueba"))


def test_adaptador_traduce_json_lista_a_proveedor_error() -> None:
    adaptador = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11434/v1",
        modelo="qwen2.5-3b-instruct",
        transport=httpx.MockTransport(lambda _: httpx.Response(200, json=["inesperado"])),
    )

    with pytest.raises(ProveedorInferenciaError, match="objeto JSON"):
        adaptador.generar_respuesta(SolicitudInferencia(prompt="Prueba"))


def test_adaptador_traduce_tokens_no_numericos_a_proveedor_error() -> None:
    adaptador = AdaptadorQvacOpenAI(
        base_url="http://qvac.local:11434/v1",
        modelo="qwen2.5-3b-instruct",
        transport=httpx.MockTransport(
            lambda _: httpx.Response(
                200,
                json={
                    "model": "qwen2.5-3b-instruct",
                    "choices": [{"message": {"role": "assistant", "content": "OK"}}],
                    "usage": {"prompt_tokens": "muchos"},
                },
            )
        ),
    )

    with pytest.raises(ProveedorInferenciaError, match="prompt_tokens"):
        adaptador.generar_respuesta(SolicitudInferencia(prompt="Prueba"))


def test_adaptador_no_expone_url_interna_en_error_de_conexion() -> None:
    def fallar_conexion(request: httpx.Request) -> httpx.Response:
        raise httpx.ConnectError("sin conexión", request=request)

    adaptador = AdaptadorQvacOpenAI(
        base_url="http://secreto.interno:11434/v1",
        modelo="qwen2.5-3b-instruct",
        transport=httpx.MockTransport(fallar_conexion),
    )

    with pytest.raises(ProveedorNoDisponibleError) as exc_info:
        adaptador.generar_respuesta(SolicitudInferencia(prompt="Prueba"))

    assert "secreto.interno" not in str(exc_info.value)


def test_configuracion_elige_modelo_y_url_desde_entorno(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setenv("SIMAP_AI_ENV", "prod")
    monkeypatch.setenv("QVAC_BASE_URL", "http://host.docker.internal:11434/v1/")
    monkeypatch.setenv("QVAC_LLM_MODEL", "llama-3.2-3b-instruct")
    monkeypatch.setenv("QVAC_TIMEOUT_SECONDS", "45")

    cfg = ConfiguracionAplicacion.desde_entorno()

    assert cfg.es_produccion is True
    assert cfg.qvac_base_url == "http://host.docker.internal:11434/v1"
    assert cfg.qvac_llm_model == "llama-3.2-3b-instruct"
    assert cfg.qvac_timeout_segundos == 45.0


def test_configuracion_rechaza_entorno_desconocido(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setenv("SIMAP_AI_ENV", "production")

    with pytest.raises(ValueError, match="SIMAP_AI_ENV"):
        ConfiguracionAplicacion.desde_entorno()
