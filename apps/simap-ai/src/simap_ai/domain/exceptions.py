"""Excepciones de dominio del servicio de IA (sin dependencias de infraestructura)."""


class DominioIAError(Exception):
    """Error base para el dominio del servicio de IA."""


class SolicitudInvalidaError(DominioIAError):
    """Se lanza cuando una solicitud incumple las invariantes del dominio."""


class ProveedorNoDisponibleError(DominioIAError):
    """Se lanza cuando el servidor de inferencia no responde o excede el timeout."""


class ProveedorInferenciaError(DominioIAError):
    """Se lanza cuando el servidor de inferencia devuelve un error o una respuesta inválida."""
