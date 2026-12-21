"""Pruebas de integración HTTP del adaptador FastAPI."""

from fastapi.testclient import TestClient

from simap_ai.domain.exceptions import (
    ProveedorInferenciaError,
    ProveedorNoDisponibleError,
)
from simap_ai.domain.models import RespuestaInferencia, SolicitudInferencia, UsoTokens
from simap_ai.infrastructure.api import crear_aplicacion
from simap_ai.infrastructure.config import ConfiguracionAplicacion


class PuertoStub:
    def __init__(
        self,
        modelo: str = "qwen2.5-3b-instruct",
        disponible: bool = True,
        error: Exception | None = None,
    ) -> None:
        self._modelo = modelo
        self._disponible = disponible
        self._error = error

    @property
    def nombre_proveedor(self) -> str:
        return "qvac"

    def obtener_modelo_configurado(self) -> str:
        return self._modelo

    def verificar_disponibilidad(self) -> bool:
        return self._disponible

    def generar_respuesta(self, solicitud: SolicitudInferencia) -> RespuestaInferencia:
        if self._error is not None:
            raise self._error
        return RespuestaInferencia(
            modelo=self._modelo,
            contenido=f"Eco: {solicitud.prompt}",
            latencia_ms=35,
            uso=UsoTokens(prompt_tokens=10, completion_tokens=4, total_tokens=14),
        )


def _config(entorno: str = "dev") -> ConfiguracionAplicacion:
    return ConfiguracionAplicacion(
        entorno=entorno,
        qvac_base_url="http://localhost:11435/v1",
        qvac_api_key="local-qvac",
        qvac_llm_model="qwen2.5-3b-instruct",
        qvac_timeout_segundos=30.0,
        qvac_health_timeout_segundos=1.5,
    )


def test_get_health_devuelve_200_con_modelo_y_estado() -> None:
    app = crear_aplicacion(PuertoStub(disponible=True), configuracion=_config("dev"))
    client = TestClient(app)

    respuesta = client.get("/health")

    assert respuesta.status_code == 200
    assert respuesta.json() == {
        "status": "UP",
        "service": "simap-ai",
        "provider": "qvac",
        "model": "qwen2.5-3b-instruct",
        "qvac_reachable": True,
    }


def test_post_prueba_responde_con_el_modelo_cargado() -> None:
    app = crear_aplicacion(PuertoStub(modelo="qwen2.5-3b-instruct"), configuracion=_config("dev"))
    client = TestClient(app)

    respuesta = client.post("/api/v1/ia/prueba", json={"prompt": "Hola QVAC"})

    assert respuesta.status_code == 200
    assert respuesta.json() == {
        "model": "qwen2.5-3b-instruct",
        "response": "Eco: Hola QVAC",
        "latency_ms": 35,
        "usage": {
            "prompt_tokens": 10,
            "completion_tokens": 4,
            "total_tokens": 14,
        },
    }


def test_post_prueba_sin_cuerpo_usa_prompt_por_defecto() -> None:
    app = crear_aplicacion(PuertoStub(), configuracion=_config("dev"))
    client = TestClient(app)

    respuesta = client.post("/api/v1/ia/prueba")

    assert respuesta.status_code == 200
    assert respuesta.json()["model"] == "qwen2.5-3b-instruct"


def test_post_prueba_con_prompt_vacio_devuelve_422() -> None:
    app = crear_aplicacion(PuertoStub(), configuracion=_config("dev"))
    client = TestClient(app)

    respuesta = client.post("/api/v1/ia/prueba", json={"prompt": "   "})

    assert respuesta.status_code == 422


def test_post_prueba_con_qvac_no_disponible_devuelve_503() -> None:
    app = crear_aplicacion(
        PuertoStub(error=ProveedorNoDisponibleError("Sin conexión con QVAC")),
        configuracion=_config("dev"),
    )
    client = TestClient(app)

    respuesta = client.post("/api/v1/ia/prueba", json={"prompt": "Hola"})

    assert respuesta.status_code == 503
    assert "QVAC" in respuesta.json()["detail"]


def test_post_prueba_con_error_de_proveedor_devuelve_502() -> None:
    app = crear_aplicacion(
        PuertoStub(error=ProveedorInferenciaError("Respuesta malformada")),
        configuracion=_config("dev"),
    )
    client = TestClient(app)

    respuesta = client.post("/api/v1/ia/prueba", json={"prompt": "Hola"})

    assert respuesta.status_code == 502


def test_get_live_devuelve_200_sin_consultar_proveedor() -> None:
    app = crear_aplicacion(PuertoStub(disponible=False), configuracion=_config("prod"))
    client = TestClient(app)

    respuesta = client.get("/live")

    assert respuesta.status_code == 200
    assert respuesta.json() == {"status": "UP", "service": "simap-ai"}


def test_swagger_y_ruta_prueba_disponibles_en_dev_y_desactivados_en_prod() -> None:
    client_dev = TestClient(crear_aplicacion(PuertoStub(), configuracion=_config("dev")))
    client_prod = TestClient(crear_aplicacion(PuertoStub(), configuracion=_config("prod")))

    assert client_dev.get("/docs").status_code == 200
    assert client_dev.get("/openapi.json").status_code == 200
    assert client_prod.get("/docs").status_code == 404
    assert client_prod.get("/openapi.json").status_code == 404
    assert client_prod.post("/api/v1/ia/prueba", json={"prompt": "Hola"}).status_code == 404
