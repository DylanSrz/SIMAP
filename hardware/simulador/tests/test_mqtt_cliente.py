"""Pruebas unitarias del adaptador MQTT y la ejecución CLI sin broker real."""

from __future__ import annotations

import json
from dataclasses import dataclass, field
from typing import Any

from simulador.cli import main
from simulador.configuracion import ConfigBrokerMqtt, construir_motor_unico
from simulador.generador import GeneradorLecturasMotor
from simulador.mqtt_cliente import PublicadorMqttMotor, ejecutar_simulacion


@dataclass
class _PublishInfoFalso:
    esperado: bool = False

    def wait_for_publish(self, timeout: float | None = None) -> None:
        self.esperado = True


@dataclass
class _ClientePahoFalso:
    client_id: str
    on_connect: Any = None
    on_disconnect: Any = None
    will: tuple[str, str, int, bool] | None = None
    auth: tuple[str, str | None] | None = None
    tls_llamado: dict[str, Any] | None = None
    tls_insecure: bool = False
    conectado_a: tuple[str, int, int] | None = None
    publicaciones: list[tuple[str, str, int, bool, _PublishInfoFalso]] = field(default_factory=list)
    loop_iniciado: bool = False
    loop_detenido: bool = False
    desconectado: bool = False

    def username_pw_set(self, username: str, password: str | None = None) -> None:
        self.auth = (username, password)

    def tls_set(self, **kwargs: Any) -> None:
        self.tls_llamado = kwargs

    def tls_insecure_set(self, value: bool) -> None:
        self.tls_insecure = value

    def will_set(self, topic: str, payload: str, qos: int, retain: bool) -> None:
        self.will = (topic, payload, qos, retain)

    def connect(self, host: str, port: int, keepalive: int) -> None:
        self.conectado_a = (host, port, keepalive)

    def loop_start(self) -> None:
        self.loop_iniciado = True
        if self.on_connect:
            self.on_connect(self, None, None, 0, None)

    def publish(self, topic: str, payload: str, qos: int, retain: bool) -> _PublishInfoFalso:
        info = _PublishInfoFalso()
        self.publicaciones.append((topic, payload, qos, retain, info))
        return info

    def disconnect(self) -> None:
        self.desconectado = True

    def loop_stop(self) -> None:
        self.loop_detenido = True


def test_publicador_mqtt_configura_lwt_tls_auth_y_publica_en_qos1() -> None:
    clientes_creados: list[_ClientePahoFalso] = []

    def fabrica(client_id: str) -> _ClientePahoFalso:
        cliente = _ClientePahoFalso(client_id=client_id)
        clientes_creados.append(cliente)
        return cliente

    motor = construir_motor_unico(
        codigo_motor="MOT-001",
        device_id="sim-mot-001",
        escenario="degradacion",
        intervalo_segundos=0.01,
    )
    broker = ConfigBrokerMqtt(
        host="ec2.simap.test",
        port=8883,
        username="simap-sim",
        password="secret",
        tls=True,
        ca_cert="/certs/ca.crt",
        qos=1,
    )

    publicador = PublicadorMqttMotor(motor, broker, client_factory=fabrica)
    generador = GeneradorLecturasMotor(motor, seed=5)

    total = ejecutar_simulacion([generador], [publicador], cantidad=2)

    assert total == 2
    assert len(clientes_creados) == 1
    cliente = clientes_creados[0]

    assert cliente.client_id == "sim-mot-001"
    assert cliente.auth == ("simap-sim", "secret")
    assert cliente.tls_llamado == {"ca_certs": "/certs/ca.crt"}
    assert cliente.will == ("simap/dispositivos/sim-mot-001/estado", "offline", 1, True)
    assert cliente.conectado_a == ("ec2.simap.test", 8883, 30)

    # 1 online + 2 lecturas + 1 offline = 4 publicaciones
    assert len(cliente.publicaciones) == 4
    assert cliente.publicaciones[0][:4] == (
        "simap/dispositivos/sim-mot-001/estado",
        "online",
        1,
        True,
    )
    assert cliente.publicaciones[1][0] == "simap/maquinas/MOT-001/lecturas"
    assert cliente.publicaciones[1][2] == 1  # QoS 1
    assert cliente.publicaciones[1][3] is False  # retain=False
    assert cliente.publicaciones[1][4].esperado is True

    payload = json.loads(cliente.publicaciones[1][1])
    assert payload["codigoMotor"] == "MOT-001"
    assert payload["origen"] == "SIMULADOR"

    assert cliente.publicaciones[-1][:4] == (
        "simap/dispositivos/sim-mot-001/estado",
        "offline",
        1,
        True,
    )
    assert cliente.desconectado is True
    assert cliente.loop_detenido is True


def test_cli_dry_run_funciona_con_un_motor_y_con_json_multi_motor() -> None:
    codigo_uno = main(
        [
            "--motor",
            "MOT-010",
            "--escenario",
            "falla",
            "--intervalo",
            "0.01",
            "--cantidad",
            "2",
            "--seed",
            "1",
            "--dry-run",
        ]
    )
    assert codigo_uno == 0

    ruta_ejemplo = str(
        __import__("pathlib").Path(__file__).resolve().parent.parent / "escenarios.example.json"
    )
    codigo_multi = main(
        [
            "--config",
            ruta_ejemplo,
            "--intervalo",
            "0.01",
            "--cantidad",
            "2",
            "--seed",
            "1",
            "--dry-run",
        ]
    )
    assert codigo_multi == 0
