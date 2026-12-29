"""Generador de lecturas sintéticas para los escenarios normal, degradación y falla."""

from __future__ import annotations

import random
from datetime import UTC, datetime, timedelta
from decimal import ROUND_HALF_UP, Decimal

from .modelos import (
    HUMEDAD_MAX_PCT,
    HUMEDAD_MIN_PCT,
    ORIGEN_SIMULADOR,
    TEMPERATURA_MAX_C,
    TEMPERATURA_MIN_C,
    ConfigMotor,
    ConfigVariable,
    Escenario,
    LecturaGenerada,
    VariableAfectada,
)

# Valores base calibrados para motores eléctricos industriales (aislamiento típico B/F):
# - normal: operación estable bajo umbrales de alerta (~55 °C, ~50 % HR)
# - degradacion: tendencia ascendente progresiva que cruza zona de alerta (~62 -> 88 °C)
# - falla: valores críticos sostenidos/crecientes por encima del umbral crítico (~96 -> 115 °C)
PRESETS_TEMPERATURA: dict[Escenario, ConfigVariable] = {
    Escenario.NORMAL: ConfigVariable(
        habilitada=True,
        base=55.0,
        pendiente=0.0,
        objetivo=None,
        ruido=1.5,
    ),
    Escenario.DEGRADACION: ConfigVariable(
        habilitada=True,
        base=62.0,
        pendiente=2.2,
        objetivo=88.0,
        ruido=0.8,
    ),
    Escenario.FALLA: ConfigVariable(
        habilitada=True,
        base=96.0,
        pendiente=1.5,
        objetivo=115.0,
        ruido=2.0,
    ),
}

PRESETS_HUMEDAD: dict[Escenario, ConfigVariable] = {
    Escenario.NORMAL: ConfigVariable(
        habilitada=True,
        base=50.0,
        pendiente=0.0,
        objetivo=None,
        ruido=2.5,
    ),
    Escenario.DEGRADACION: ConfigVariable(
        habilitada=True,
        base=58.0,
        pendiente=1.8,
        objetivo=84.0,
        ruido=1.2,
    ),
    Escenario.FALLA: ConfigVariable(
        habilitada=True,
        base=88.0,
        pendiente=0.8,
        objetivo=96.0,
        ruido=1.5,
    ),
}


def crear_variables_por_escenario(
    escenario: Escenario,
    variable_afectada: VariableAfectada = VariableAfectada.AMBAS,
) -> tuple[ConfigVariable, ConfigVariable]:
    """Devuelve la pareja `(temperatura, humedad)` por defecto para un escenario."""
    escenario_temp = (
        Escenario.NORMAL
        if variable_afectada == VariableAfectada.HUMEDAD
        else escenario
    )
    escenario_hum = (
        Escenario.NORMAL
        if variable_afectada == VariableAfectada.TEMPERATURA
        else escenario
    )
    return PRESETS_TEMPERATURA[escenario_temp], PRESETS_HUMEDAD[escenario_hum]


def redondear_dos_decimales(valor: float) -> float:
    """Redondea a 2 decimales con HALF_UP para coincidir con `LecturaSensor.java`."""
    cuantizado = Decimal(str(valor)).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)
    return float(cuantizado)


def calcular_valor_variable(
    config: ConfigVariable,
    paso: int,
    rng: random.Random,
    limite_min: float,
    limite_max: float,
) -> float | None:
    """Calcula el siguiente valor acotado y redondeado para una variable."""
    if not config.habilitada:
        return None

    valor = config.base + (paso * config.pendiente)
    if config.objetivo is not None:
        if config.pendiente > 0:
            valor = min(valor, config.objetivo)
        elif config.pendiente < 0:
            valor = max(valor, config.objetivo)

    if config.ruido > 0:
        valor += rng.uniform(-config.ruido, config.ruido)

    piso = limite_min if config.minimo is None else max(limite_min, config.minimo)
    techo = limite_max if config.maximo is None else min(limite_max, config.maximo)
    valor_acotado = max(piso, min(techo, valor))
    return redondear_dos_decimales(valor_acotado)


class GeneradorLecturasMotor:
    """Mantiene el estado de paso y genera lecturas secuenciales para un motor."""

    def __init__(self, config: ConfigMotor, seed: int | None = None) -> None:
        self.config = config
        self._rng = random.Random(seed)
        self._paso = 0
        self._ultimo_timestamp_ms: int | None = None

    @property
    def paso_actual(self) -> int:
        return self._paso

    def siguiente(self, ahora: datetime | None = None) -> LecturaGenerada:
        """Genera la siguiente lectura del motor respetando el contrato MQTT."""
        paso = self._paso
        temperatura = calcular_valor_variable(
            self.config.temperatura,
            paso,
            self._rng,
            TEMPERATURA_MIN_C,
            TEMPERATURA_MAX_C,
        )
        humedad = calcular_valor_variable(
            self.config.humedad,
            paso,
            self._rng,
            HUMEDAD_MIN_PCT,
            HUMEDAD_MAX_PCT,
        )

        timestamp = self._formatear_timestamp_unico(ahora)
        extra = {
            **self.config.extra_fijo,
            "simulador": True,
            "escenario": self.config.escenario.value,
            "paso": paso,
        }

        self._paso += 1
        return LecturaGenerada(
            device_id=self.config.device_id,
            codigo_motor=self.config.codigo_motor,
            temperatura_c=temperatura,
            humedad_relativa_pct=humedad,
            timestamp=timestamp,
            origen=ORIGEN_SIMULADOR,
            extra=extra,
        )

    def _formatear_timestamp_unico(self, ahora: datetime | None) -> str:
        instante = datetime.now(UTC) if ahora is None else ahora.astimezone(UTC)
        actual_ms = int(instante.timestamp() * 1000)

        # Garantiza marcas temporales estrictamente crecientes para el mismo deviceId,
        # evitando colisiones con la restricción UNIQUE (dispositivo_iot_id, registrado_en).
        if self._ultimo_timestamp_ms is not None and actual_ms <= self._ultimo_timestamp_ms:
            actual_ms = self._ultimo_timestamp_ms + 1
            instante = datetime.fromtimestamp(0, tz=UTC) + timedelta(milliseconds=actual_ms)
        else:
            instante = datetime.fromtimestamp(0, tz=UTC) + timedelta(milliseconds=actual_ms)

        self._ultimo_timestamp_ms = actual_ms
        return instante.isoformat(timespec="milliseconds").replace("+00:00", "Z")
