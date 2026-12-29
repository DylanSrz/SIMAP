"""Pruebas unitarias de validación y carga de configuración del simulador."""

from __future__ import annotations

import json
from pathlib import Path

import pytest

from simulador.configuracion import (
    cargar_archivo_env,
    cargar_motores_desde_json,
    construir_motor_unico,
    resolver_config_broker,
)
from simulador.modelos import Escenario


def test_escenario_acepta_tildes_y_mayusculas() -> None:
    assert Escenario.desde_texto("Degradación") == Escenario.DEGRADACION
    assert Escenario.desde_texto("FALLA") == Escenario.FALLA
    assert Escenario.desde_texto(" normal ") == Escenario.NORMAL


def test_carga_archivo_ejemplo_multi_motor() -> None:
    ruta_ejemplo = Path(__file__).resolve().parent.parent / "escenarios.example.json"
    motores = cargar_motores_desde_json(ruta_ejemplo)

    assert len(motores) == 3
    assert [m.codigo_motor for m in motores] == ["MOT-001", "MOT-002", "MOT-003"]
    assert [m.escenario for m in motores] == [
        Escenario.NORMAL,
        Escenario.DEGRADACION,
        Escenario.FALLA,
    ]
    assert motores[0].topico_lecturas() == "simap/maquinas/MOT-001/lecturas"
    assert motores[0].topico_estado() == "simap/dispositivos/sim-mot-001/estado"


def test_rechaza_device_id_duplicado_entre_motores(tmp_path: Path) -> None:
    archivo = tmp_path / "duplicado.json"
    archivo.write_text(
        json.dumps(
            {
                "motores": [
                    {"codigoMotor": "MOT-001", "deviceId": "sim-unico", "escenario": "normal"},
                    {"codigoMotor": "MOT-002", "deviceId": "sim-unico", "escenario": "falla"},
                ]
            }
        ),
        encoding="utf-8",
    )

    with pytest.raises(ValueError, match="deviceId duplicado"):
        cargar_motores_desde_json(archivo)


def test_rechaza_codigo_motor_invalido_o_muy_largo() -> None:
    with pytest.raises(ValueError, match="codigoMotor"):
        construir_motor_unico(codigo_motor="MOT/001")

    with pytest.raises(ValueError, match="máximo de 50"):
        construir_motor_unico(codigo_motor="M" * 51)

    with pytest.raises(ValueError, match="máximo de 100"):
        construir_motor_unico(codigo_motor="MOT-001", device_id="d" * 101)


def test_rechaza_deshabilitar_ambas_variables() -> None:
    with pytest.raises(ValueError, match="solo-temperatura"):
        construir_motor_unico(
            codigo_motor="MOT-001",
            solo_temperatura=True,
            solo_humedad=True,
        )


def test_rechaza_valores_fuera_de_rango_fisico() -> None:
    with pytest.raises(ValueError, match="temperatura.base"):
        construir_motor_unico(codigo_motor="MOT-001", temp_overrides={"base": 300.0})

    with pytest.raises(ValueError, match="humedad.base"):
        construir_motor_unico(codigo_motor="MOT-001", hum_overrides={"base": 120.0})

    with pytest.raises(ValueError, match="ruido"):
        construir_motor_unico(codigo_motor="MOT-001", temp_overrides={"ruido": -1.0})


def test_resuelve_broker_local_y_ec2_con_precedencia_cli(tmp_path: Path) -> None:
    archivo_env = tmp_path / ".env"
    archivo_env.write_text(
        "\n".join(
            [
                "# comentario",
                "MQTT_HOST=ec2.simap.internal",
                "MQTT_USERNAME=simulador",
                'MQTT_PASSWORD="clave-secreta"',
                "MQTT_TLS=true",
                "MQTT_QOS=1",
            ]
        ),
        encoding="utf-8",
    )

    entorno = cargar_archivo_env(archivo_env)
    cfg_ec2 = resolver_config_broker(entorno)
    assert cfg_ec2.host == "ec2.simap.internal"
    assert cfg_ec2.port == 8883  # puerto por defecto con TLS
    assert cfg_ec2.username == "simulador"
    assert cfg_ec2.password == "clave-secreta"
    assert cfg_ec2.tls is True

    cfg_override = resolver_config_broker(entorno, host="localhost", port=1883, tls=False)
    assert cfg_override.host == "localhost"
    assert cfg_override.port == 1883
    assert cfg_override.tls is False
