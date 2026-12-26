"""Adaptador de entrada HTTP (FastAPI) para simap-ai."""

from fastapi import FastAPI, HTTPException, status
from pydantic import BaseModel, Field

from simap_ai.application.ports import PuertoInferencia
from simap_ai.application.use_cases import ConsultarSaludServicio, EjecutarPruebaInferencia
from simap_ai.domain.exceptions import (
    ProveedorInferenciaError,
    ProveedorNoDisponibleError,
    SolicitudInvalidaError,
)
from simap_ai.infrastructure.config import ConfiguracionAplicacion


class RespuestaLivenessDTO(BaseModel):
    """Contrato HTTP ligero de GET /live."""

    status: str
    service: str


class RespuestaSaludDTO(BaseModel):
    """Contrato HTTP de GET /health."""

    status: str
    service: str
    provider: str
    model: str
    qvac_reachable: bool


class SolicitudPruebaDTO(BaseModel):
    """Contrato HTTP de entrada para POST /api/v1/ia/prueba."""

    prompt: str | None = Field(
        default=None,
        description="Texto opcional de verificación; si se omite se usa un prompt de prueba.",
    )


class UsoTokensDTO(BaseModel):
    """Resumen de tokens consumidos en la inferencia."""

    prompt_tokens: int
    completion_tokens: int
    total_tokens: int


class RespuestaPruebaDTO(BaseModel):
    """Contrato HTTP de salida para POST /api/v1/ia/prueba."""

    model: str
    response: str
    latency_ms: int
    usage: UsoTokensDTO


def crear_aplicacion(
    puerto_inferencia: PuertoInferencia,
    configuracion: ConfiguracionAplicacion | None = None,
) -> FastAPI:
    """Construye la aplicación FastAPI ensamblando los casos de uso sobre el puerto dado."""
    cfg = configuracion or ConfiguracionAplicacion.desde_entorno()
    docs_url = None if cfg.es_produccion else "/docs"
    openapi_url = None if cfg.es_produccion else "/openapi.json"

    app = FastAPI(
        title="SIMAP AI Service",
        version="0.1.0",
        description="Microservicio de inferencia de IA de SIMAP con QVAC (ADR 0004).",
        docs_url=docs_url,
        openapi_url=openapi_url,
        redoc_url=None,
    )

    consultar_salud = ConsultarSaludServicio(puerto_inferencia)
    ejecutar_prueba = EjecutarPruebaInferencia(puerto_inferencia)

    @app.get("/live", response_model=RespuestaLivenessDTO, tags=["salud"])
    def verificar_vida() -> RespuestaLivenessDTO:
        return RespuestaLivenessDTO(status="UP", service="simap-ai")

    @app.get("/health", response_model=RespuestaSaludDTO, tags=["salud"])
    def obtener_salud() -> RespuestaSaludDTO:
        resultado = consultar_salud.ejecutar()
        return RespuestaSaludDTO(
            status=resultado.estado,
            service=resultado.servicio,
            provider=resultado.proveedor,
            model=resultado.modelo,
            qvac_reachable=resultado.proveedor_disponible,
        )

    if not cfg.es_produccion:

        @app.post("/api/v1/ia/prueba", response_model=RespuestaPruebaDTO, tags=["prueba"])
        def probar_modelo(cuerpo: SolicitudPruebaDTO | None = None) -> RespuestaPruebaDTO:
            prompt = cuerpo.prompt if cuerpo is not None else None
            try:
                resultado = ejecutar_prueba.ejecutar(prompt=prompt)
            except SolicitudInvalidaError as exc:
                raise HTTPException(
                    status_code=422,
                    detail=str(exc),
                ) from exc
            except ProveedorNoDisponibleError as exc:
                raise HTTPException(
                    status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                    detail=str(exc),
                ) from exc
            except ProveedorInferenciaError as exc:
                raise HTTPException(
                    status_code=status.HTTP_502_BAD_GATEWAY,
                    detail=str(exc),
                ) from exc

            return RespuestaPruebaDTO(
                model=resultado.modelo,
                response=resultado.contenido,
                latency_ms=resultado.latencia_ms,
                usage=UsoTokensDTO(
                    prompt_tokens=resultado.uso.prompt_tokens,
                    completion_tokens=resultado.uso.completion_tokens,
                    total_tokens=resultado.uso.total_tokens,
                ),
            )

    return app
