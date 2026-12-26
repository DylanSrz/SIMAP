"""Capa de dominio puro del servicio de IA."""

from simap_ai.domain.exceptions import (
    DominioIAError,
    ProveedorInferenciaError,
    ProveedorNoDisponibleError,
    SolicitudInvalidaError,
)
from simap_ai.domain.models import (
    EstadoServicio,
    RespuestaInferencia,
    SolicitudInferencia,
    UsoTokens,
)

__all__ = [
    "DominioIAError",
    "EstadoServicio",
    "ProveedorInferenciaError",
    "ProveedorNoDisponibleError",
    "RespuestaInferencia",
    "SolicitudInvalidaError",
    "SolicitudInferencia",
    "UsoTokens",
]
