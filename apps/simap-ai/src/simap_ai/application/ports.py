"""Puertos de salida de la capa de aplicación."""

from typing import Protocol

from simap_ai.domain.models import RespuestaInferencia, SolicitudInferencia


class PuertoInferencia(Protocol):
    """Contrato que debe implementar cualquier adaptador de inferencia (por ejemplo, QVAC)."""

    @property
    def nombre_proveedor(self) -> str:
        """Identificador corto del proveedor (por ejemplo, 'qvac')."""
        ...

    def obtener_modelo_configurado(self) -> str:
        """Devuelve el nombre del modelo seleccionado por configuración."""
        ...

    def verificar_disponibilidad(self) -> bool:
        """Comprueba si el servidor de inferencia responde y está accesible."""
        ...

    def generar_respuesta(self, solicitud: SolicitudInferencia) -> RespuestaInferencia:
        """Envía una solicitud al modelo configurado y devuelve la respuesta normalizada."""
        ...
