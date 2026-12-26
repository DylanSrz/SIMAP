"""Entidades y value objects de dominio puro para simap-ai."""

from dataclasses import dataclass

from simap_ai.domain.exceptions import SolicitudInvalidaError

LONGITUD_MAXIMA_PROMPT = 2000
TEMPERATURA_MINIMA = 0.0
TEMPERATURA_MAXIMA = 2.0
PROMPT_PRUEBA_PREDETERMINADO = (
    "Responde únicamente con 'OK' para verificar que el modelo está cargado."
)


@dataclass(frozen=True, slots=True)
class SolicitudInferencia:
    """Solicitud validada hacia el motor de inferencia."""

    prompt: str
    sistema: str | None = None
    temperatura: float = 0.2
    max_tokens: int = 256

    def __post_init__(self) -> None:
        prompt_limpio = self.prompt.strip()
        if not prompt_limpio:
            raise SolicitudInvalidaError("El prompt no puede estar vacío.")
        if len(prompt_limpio) > LONGITUD_MAXIMA_PROMPT:
            raise SolicitudInvalidaError(
                f"El prompt supera el máximo permitido de {LONGITUD_MAXIMA_PROMPT} caracteres."
            )
        if not (TEMPERATURA_MINIMA <= self.temperatura <= TEMPERATURA_MAXIMA):
            raise SolicitudInvalidaError(
                f"La temperatura debe estar entre {TEMPERATURA_MINIMA} y {TEMPERATURA_MAXIMA}."
            )
        if self.max_tokens <= 0:
            raise SolicitudInvalidaError("max_tokens debe ser mayor a cero.")

        object.__setattr__(self, "prompt", prompt_limpio)
        if self.sistema is not None:
            sistema_limpio = self.sistema.strip()
            object.__setattr__(self, "sistema", sistema_limpio or None)


@dataclass(frozen=True, slots=True)
class UsoTokens:
    """Conteo de tokens reportado por el proveedor de inferencia."""

    prompt_tokens: int = 0
    completion_tokens: int = 0
    total_tokens: int = 0

    def __post_init__(self) -> None:
        if self.prompt_tokens < 0 or self.completion_tokens < 0 or self.total_tokens < 0:
            raise SolicitudInvalidaError("El conteo de tokens no puede ser negativo.")


@dataclass(frozen=True, slots=True)
class RespuestaInferencia:
    """Resultado normalizado de una llamada al motor de inferencia."""

    modelo: str
    contenido: str
    latencia_ms: int
    uso: UsoTokens

    def __post_init__(self) -> None:
        if not self.modelo.strip():
            raise SolicitudInvalidaError("El nombre del modelo no puede estar vacío.")
        if not self.contenido.strip():
            raise SolicitudInvalidaError("La respuesta del modelo no puede estar vacía.")
        if self.latencia_ms < 0:
            raise SolicitudInvalidaError("La latencia no puede ser negativa.")


@dataclass(frozen=True, slots=True)
class EstadoServicio:
    """Estado de salud del microservicio y del proveedor configurado."""

    estado: str
    servicio: str
    proveedor: str
    modelo: str
    proveedor_disponible: bool
