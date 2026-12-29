"""Modelos y reglas de validación del simulador de lecturas MQTT de SIMAP.

Los rangos físicos y longitudes máximas coinciden exactamente con
`com.simap.core.lecturas.domain.LecturaSensor` y `docs/eventos.md`.
"""

from __future__ import annotations

import json
import math
import unicodedata
from dataclasses import dataclass, field
from enum import StrEnum
from typing import Any

LONGITUD_MAX_DEVICE_ID = 100
LONGITUD_MAX_CODIGO_MOTOR = 50

TEMPERATURA_MIN_C = -40.0
TEMPERATURA_MAX_C = 250.0
HUMEDAD_MIN_PCT = 0.0
HUMEDAD_MAX_PCT = 100.0

ORIGEN_SIMULADOR = "SIMULADOR"
CARACTERES_PROHIBIDOS_MQTT = ("/", "+", "#")


class Escenario(StrEnum):
    """Escenarios de operación soportados por el simulador."""

    NORMAL = "normal"
    DEGRADACION = "degradacion"
    FALLA = "falla"

    @classmethod
    def desde_texto(cls, valor: str) -> Escenario:
        """Convierte texto (con o sin tildes/mayúsculas) al escenario correspondiente."""
        if not isinstance(valor, str) or not valor.strip():
            raise ValueError("El escenario no puede estar vacío (usa normal, degradacion o falla)")
        normalizado = _quitar_tildes(valor.strip().lower())
        try:
            return cls(normalizado)
        except ValueError as exc:
            validos = ", ".join(e.value for e in cls)
            raise ValueError(
                f"Escenario no válido '{valor}'. Valores permitidos: {validos}"
            ) from exc


class VariableAfectada(StrEnum):
    """Indica qué variable(s) siguen el escenario de degradación o falla."""

    AMBAS = "ambas"
    TEMPERATURA = "temperatura"
    HUMEDAD = "humedad"

    @classmethod
    def desde_texto(cls, valor: str) -> VariableAfectada:
        if not isinstance(valor, str) or not valor.strip():
            raise ValueError("La variable afectada no puede estar vacía")
        normalizado = _quitar_tildes(valor.strip().lower())
        try:
            return cls(normalizado)
        except ValueError as exc:
            validos = ", ".join(v.value for v in cls)
            raise ValueError(
                f"Variable afectada no válida '{valor}'. Valores permitidos: {validos}"
            ) from exc


@dataclass(frozen=True)
class ConfigVariable:
    """Parámetros de simulación para una variable física (temperatura o humedad)."""

    habilitada: bool = True
    base: float = 0.0
    pendiente: float = 0.0
    objetivo: float | None = None
    ruido: float = 0.0
    minimo: float | None = None
    maximo: float | None = None

    def validar(self, nombre: str, limite_min: float, limite_max: float) -> None:
        """Valida que los parámetros estén dentro de los límites físicos del contrato."""
        if not self.habilitada:
            return

        _validar_numero_finito(self.base, f"{nombre}.base")
        _validar_numero_finito(self.pendiente, f"{nombre}.pendiente")
        _validar_numero_finito(self.ruido, f"{nombre}.ruido")

        if self.ruido < 0:
            raise ValueError(f"{nombre}.ruido debe ser mayor o igual a 0")

        if not (limite_min <= self.base <= limite_max):
            raise ValueError(
                f"{nombre}.base ({self.base}) debe estar entre {limite_min} y {limite_max}"
            )

        if self.objetivo is not None:
            _validar_numero_finito(self.objetivo, f"{nombre}.objetivo")
            if not (limite_min <= self.objetivo <= limite_max):
                raise ValueError(
                    f"{nombre}.objetivo ({self.objetivo}) debe estar entre "
                    f"{limite_min} y {limite_max}"
                )

        if self.minimo is not None:
            _validar_numero_finito(self.minimo, f"{nombre}.minimo")
            if not (limite_min <= self.minimo <= limite_max):
                raise ValueError(
                    f"{nombre}.minimo ({self.minimo}) debe estar entre "
                    f"{limite_min} y {limite_max}"
                )

        if self.maximo is not None:
            _validar_numero_finito(self.maximo, f"{nombre}.maximo")
            if not (limite_min <= self.maximo <= limite_max):
                raise ValueError(
                    f"{nombre}.maximo ({self.maximo}) debe estar entre "
                    f"{limite_min} y {limite_max}"
                )

        if self.minimo is not None and self.maximo is not None and self.minimo > self.maximo:
            raise ValueError(
                f"{nombre}.minimo ({self.minimo}) no puede ser mayor que "
                f"{nombre}.maximo ({self.maximo})"
            )


@dataclass(frozen=True)
class ConfigMotor:
    """Configuración completa de simulación para un motor eléctrico."""

    codigo_motor: str
    device_id: str
    escenario: Escenario
    temperatura: ConfigVariable
    humedad: ConfigVariable
    intervalo_segundos: float = 5.0
    extra_fijo: dict[str, Any] = field(default_factory=dict)

    def __post_init__(self) -> None:
        codigo = self.codigo_motor.strip() if isinstance(self.codigo_motor, str) else ""
        if not codigo:
            raise ValueError("Se requiere codigoMotor no vacío")
        if len(codigo) > LONGITUD_MAX_CODIGO_MOTOR:
            raise ValueError(
                f"codigoMotor '{codigo}' supera el máximo de {LONGITUD_MAX_CODIGO_MOTOR} caracteres"
            )
        if any(c in codigo for c in CARACTERES_PROHIBIDOS_MQTT) or any(c.isspace() for c in codigo):
            raise ValueError(
                f"codigoMotor '{codigo}' no puede contener espacios ni caracteres '/', '+', '#'"
            )
        object.__setattr__(self, "codigo_motor", codigo)

        dev_id = self.device_id.strip() if isinstance(self.device_id, str) else ""
        if not dev_id:
            dev_id = f"sim-{codigo.lower()}"
        if len(dev_id) > LONGITUD_MAX_DEVICE_ID:
            raise ValueError(
                f"deviceId '{dev_id}' supera el máximo de {LONGITUD_MAX_DEVICE_ID} caracteres"
            )
        if any(c in dev_id for c in CARACTERES_PROHIBIDOS_MQTT) or any(c.isspace() for c in dev_id):
            raise ValueError(
                f"deviceId '{dev_id}' no puede contener espacios ni caracteres '/', '+', '#'"
            )
        object.__setattr__(self, "device_id", dev_id)

        if not self.temperatura.habilitada and not self.humedad.habilitada:
            raise ValueError(
                f"El motor '{codigo}' debe tener habilitada al menos temperatura o humedad"
            )

        self.temperatura.validar(f"{codigo}.temperatura", TEMPERATURA_MIN_C, TEMPERATURA_MAX_C)
        self.humedad.validar(f"{codigo}.humedad", HUMEDAD_MIN_PCT, HUMEDAD_MAX_PCT)

        _validar_numero_finito(self.intervalo_segundos, f"{codigo}.intervaloSegundos")
        if self.intervalo_segundos <= 0:
            raise ValueError(f"{codigo}.intervaloSegundos debe ser mayor que 0")

    def topico_lecturas(self, prefijo: str = "simap/maquinas") -> str:
        """Devuelve el tópico de lecturas: `simap/maquinas/<codigo_interno>/lecturas`."""
        prefijo_limpio = prefijo.strip().strip("/")
        return f"{prefijo_limpio}/{self.codigo_motor}/lecturas"

    def topico_estado(self) -> str:
        """Devuelve el tópico LWT de conectividad: `simap/dispositivos/<deviceId>/estado`."""
        return f"simap/dispositivos/{self.device_id}/estado"


@dataclass(frozen=True)
class LecturaGenerada:
    """Lectura lista para serializarse al contrato JSON de `docs/eventos.md`."""

    device_id: str
    codigo_motor: str
    temperatura_c: float | None
    humedad_relativa_pct: float | None
    timestamp: str
    origen: str = ORIGEN_SIMULADOR
    extra: dict[str, Any] = field(default_factory=dict)

    def a_payload_dict(self) -> dict[str, Any]:
        return {
            "deviceId": self.device_id,
            "codigoMotor": self.codigo_motor,
            "temperaturaC": self.temperatura_c,
            "humedadRelativaPct": self.humedad_relativa_pct,
            "timestamp": self.timestamp,
            "origen": self.origen,
            "extra": dict(self.extra),
        }

    def a_json(self) -> str:
        return json.dumps(self.a_payload_dict(), ensure_ascii=False, separators=(",", ":"))


def _quitar_tildes(texto: str) -> str:
    normalizado = unicodedata.normalize("NFD", texto)
    return "".join(c for c in normalizado if unicodedata.category(c) != "Mn")


def _validar_numero_finito(valor: float, etiqueta: str) -> None:
    if isinstance(valor, bool) or not isinstance(valor, (int, float)) or not math.isfinite(valor):
        raise ValueError(f"{etiqueta} debe ser un número finito válido")
