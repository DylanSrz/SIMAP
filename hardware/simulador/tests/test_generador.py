"""Pruebas unitarias del generador de lecturas y escenarios del simulador."""

from __future__ import annotations

import json
from datetime import UTC, datetime

from simulador.configuracion import construir_motor_unico
from simulador.generador import GeneradorLecturasMotor, redondear_dos_decimales
from simulador.modelos import (
    HUMEDAD_MAX_PCT,
    HUMEDAD_MIN_PCT,
    ORIGEN_SIMULADOR,
    TEMPERATURA_MAX_C,
    TEMPERATURA_MIN_C,
    ConfigMotor,
    ConfigVariable,
    Escenario,
)


def test_escenario_normal_mantiene_valores_estables_alrededor_de_la_base() -> None:
    motor = construir_motor_unico(codigo_motor="MOT-001", escenario="normal")
    generador = GeneradorLecturasMotor(motor, seed=42)

    lecturas = [generador.siguiente() for _ in range(15)]

    for lectura in lecturas:
        assert lectura.origen == ORIGEN_SIMULADOR
        assert lectura.device_id == "sim-mot-001"
        assert lectura.codigo_motor == "MOT-001"
        assert lectura.temperatura_c is not None
        assert lectura.humedad_relativa_pct is not None
        assert 53.5 <= lectura.temperatura_c <= 56.5
        assert 47.5 <= lectura.humedad_relativa_pct <= 52.5
        assert lectura.extra["escenario"] == "normal"


def test_escenario_degradacion_crece_progresivamente_hasta_objetivo() -> None:
    motor = construir_motor_unico(
        codigo_motor="MOT-002",
        escenario="degradacion",
        temp_overrides={"base": 60.0, "pendiente": 5.0, "objetivo": 80.0, "ruido": 0.0},
        hum_overrides={"base": 50.0, "pendiente": 4.0, "objetivo": 70.0, "ruido": 0.0},
    )
    generador = GeneradorLecturasMotor(motor, seed=7)

    lecturas = [generador.siguiente() for _ in range(7)]
    temperaturas = [lec.temperatura_c for lec in lecturas]
    humedades = [lec.humedad_relativa_pct for lec in lecturas]

    assert temperaturas == [60.0, 65.0, 70.0, 75.0, 80.0, 80.0, 80.0]
    assert humedades == [50.0, 54.0, 58.0, 62.0, 66.0, 70.0, 70.0]


def test_escenario_falla_supera_umbrales_criticos_desde_el_inicio() -> None:
    motor = construir_motor_unico(codigo_motor="MOT-003", escenario="falla")
    generador = GeneradorLecturasMotor(motor, seed=99)

    primera = generador.siguiente()
    assert primera.temperatura_c is not None and primera.temperatura_c >= 94.0
    assert primera.humedad_relativa_pct is not None and primera.humedad_relativa_pct >= 86.0
    assert primera.extra["escenario"] == "falla"


def test_variable_afectada_permite_degradar_solo_temperatura_y_dejar_humedad_normal() -> None:
    motor = construir_motor_unico(
        codigo_motor="MOT-004",
        escenario="degradacion",
        variable_afectada="temperatura",
    )
    generador = GeneradorLecturasMotor(motor, seed=10)

    lecturas = [generador.siguiente() for _ in range(10)]
    assert lecturas[-1].temperatura_c is not None and lecturas[-1].temperatura_c > 80.0
    assert all(
        lec.humedad_relativa_pct is not None and 47.0 <= lec.humedad_relativa_pct <= 53.0
        for lec in lecturas
    )


def test_permite_emitir_solo_temperatura_o_solo_humedad() -> None:
    motor_temp = construir_motor_unico(codigo_motor="MOT-T", solo_temperatura=True)
    lectura_t = GeneradorLecturasMotor(motor_temp, seed=1).siguiente()
    assert lectura_t.temperatura_c is not None
    assert lectura_t.humedad_relativa_pct is None

    motor_hum = construir_motor_unico(codigo_motor="MOT-H", solo_humedad=True)
    lectura_h = GeneradorLecturasMotor(motor_hum, seed=1).siguiente()
    assert lectura_h.temperatura_c is None
    assert lectura_h.humedad_relativa_pct is not None


def test_acota_valores_a_limites_fisicos_del_contrato_simap_core() -> None:
    motor = ConfigMotor(
        codigo_motor="MOT-LIM",
        device_id="sim-lim",
        escenario=Escenario.FALLA,
        temperatura=ConfigVariable(habilitada=True, base=248.0, pendiente=10.0, ruido=5.0),
        humedad=ConfigVariable(habilitada=True, base=99.0, pendiente=5.0, ruido=5.0),
    )
    generador = GeneradorLecturasMotor(motor, seed=3)

    for _ in range(10):
        lectura = generador.siguiente()
        assert lectura.temperatura_c is not None
        assert lectura.humedad_relativa_pct is not None
        assert TEMPERATURA_MIN_C <= lectura.temperatura_c <= TEMPERATURA_MAX_C
        assert HUMEDAD_MIN_PCT <= lectura.humedad_relativa_pct <= HUMEDAD_MAX_PCT


def test_payload_json_cumple_contrato_eventos_y_timestamps_unicos() -> None:
    motor = construir_motor_unico(codigo_motor="MOT-001", device_id="sim-mot-001")
    generador = GeneradorLecturasMotor(motor, seed=123)
    mismo_instante = datetime(2026, 12, 29, 15, 30, 0, tzinfo=UTC)

    l1 = generador.siguiente(ahora=mismo_instante)
    l2 = generador.siguiente(ahora=mismo_instante)

    assert l1.timestamp == "2026-12-29T15:30:00.000Z"
    assert l2.timestamp == "2026-12-29T15:30:00.001Z"

    datos = json.loads(l1.a_json())
    assert set(datos.keys()) == {
        "deviceId",
        "codigoMotor",
        "temperaturaC",
        "humedadRelativaPct",
        "timestamp",
        "origen",
        "extra",
    }
    assert datos["deviceId"] == "sim-mot-001"
    assert datos["codigoMotor"] == "MOT-001"
    assert datos["origen"] == "SIMULADOR"
    assert datos["extra"]["paso"] == 0
    assert datos["extra"]["simulador"] is True


def test_redondeo_half_up_a_dos_decimales() -> None:
    assert redondear_dos_decimales(68.455) == 68.46
    assert redondear_dos_decimales(54.2) == 54.2


def test_semilla_produce_secuencia_reproducible() -> None:
    motor = construir_motor_unico(codigo_motor="MOT-DET", escenario="degradacion")
    instante = datetime(2026, 12, 29, 16, 0, 0, tzinfo=UTC)

    g1 = GeneradorLecturasMotor(motor, seed=2026)
    g2 = GeneradorLecturasMotor(motor, seed=2026)

    assert [g1.siguiente(instante).a_json() for _ in range(5)] == [
        g2.siguiente(instante).a_json() for _ in range(5)
    ]
