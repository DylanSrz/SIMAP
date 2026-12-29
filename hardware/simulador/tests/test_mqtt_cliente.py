"""Pruebas unitarias del adaptador MQTT y la ejecución CLI sin broker real."""

from __future__ import annotations

import json
import logging
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

import pytest

from simulador.cli import main
from simulador.configuracion import ConfigBrokerMqtt, construir_motor_unico
from simulador.generador import GeneradorLecturasMotor
from simulador.mqtt_cliente import PublicadorMqttMotor, ejecutar_simulacion


@dataclass
class _PublishInfoFalso:
    rc: int = 0
    publicado: bool = True
    error_espera: Exception | None = None
    esperado: bool = False

    def wait_for_publish(self, timeout: float | None = None) -> None:
        self.esperado = True
        if self.error_espera is not None:
            raise self.error_espera

    def is_published(self) -> bool:
        return self.publicado


@dataclass
class _ClientePahoFalso:
    client_id: str
    on_connect: Any = None
    on_disconnect: Any = None
    will: tuple[str, str, int, bool] | None = None
    auth: tuple[str, str | None] | None = None
    tls_llamado: dict[str, Any] | None = None
    tls_insecure: bool = False
    reconnect_delay: tuple[int, int] | None = None
    conectado_a: tuple[str, int, int] | None = None
    publicaciones: list[tuple[str, str, int, bool, _PublishInfoFalso]] = field(default_factory=list)
    proxima_respuesta_lectura: list[_PublishInfoFalso] = field(default_factory=list)
    loop_iniciado: bool = False
    loop_detenido: bool = False
    desconectado: bool = False

    def reconnect_delay_set(self, min_delay: int = 1, max_delay: int = 120) -> None:
        self.reconnect_delay = (min_delay, max_delay)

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
        if "/lecturas" in topic and self.proxima_respuesta_lectura:
            info = self.proxima_respuesta_lectura.pop(0)
        else:
            info = _PublishInfoFalso()
        self.publicaciones.append((topic, payload, qos, retain, info))
        return info

    def simular_desconexion(self, reason_code: int = 1) -> None:
        if self.on_disconnect:
            self.on_disconnect(self, None, None, reason_code, None)

    def simular_reconexion(self) -> None:
        if self.on_connect:
            self.on_connect(self, None, None, 0, None)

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
    assert cliente.reconnect_delay == (1, 10)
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


def test_publicador_sobrevive_a_desconexion_runtime_error_y_restaura_online_al_reconectar(
    caplog: pytest.LogCaptureFixture,
) -> None:
    cliente = _ClientePahoFalso(
        client_id="sim-mot-001",
        proxima_respuesta_lectura=[
            _PublishInfoFalso(publicado=True),
            _PublishInfoFalso(error_espera=RuntimeError("The client is not currently connected.")),
            _PublishInfoFalso(publicado=True),
        ],
    )
    motor = construir_motor_unico(
        codigo_motor="MOT-001",
        device_id="sim-mot-001",
        escenario="normal",
        intervalo_segundos=0.01,
    )
    broker = ConfigBrokerMqtt(host="localhost", port=1883, qos=1)
    publicador = PublicadorMqttMotor(motor, broker, client_factory=lambda _cid: cliente)
    generador = GeneradorLecturasMotor(motor, seed=11)

    with caplog.at_level(logging.INFO, logger="simap.simulador.mqtt"):
        publicador.conectar()
        assert publicador.publicar(generador.siguiente()) is True

        # Caso 1: el socket cae justo en wait_for_publish -> RuntimeError no mata el proceso
        assert publicador.publicar(generador.siguiente()) is False

        # Caso 2: el cliente queda desconectado -> omite lectura sin lanzar excepciones
        cliente.simular_desconexion(reason_code=1)
        assert publicador.publicar(generador.siguiente()) is False

        # Caso 3: paho reconecta -> vuelve a publicar "online" retenido y retoma lecturas
        cliente.simular_reconexion()
        assert publicador.publicar(generador.siguiente()) is True
        publicador.desconectar()

    estados_lwt = [
        (topic, payload, retain)
        for topic, payload, _qos, retain, _info in cliente.publicaciones
        if topic == "simap/dispositivos/sim-mot-001/estado"
    ]
    assert estados_lwt == [
        ("simap/dispositivos/sim-mot-001/estado", "online", True),
        ("simap/dispositivos/sim-mot-001/estado", "online", True),
        ("simap/dispositivos/sim-mot-001/estado", "offline", True),
    ]
    assert "estado LWT 'online' restaurado" in caplog.text


def test_publicador_detecta_timeout_sin_puback_y_no_registra_publicado(
    caplog: pytest.LogCaptureFixture,
) -> None:
    cliente = _ClientePahoFalso(
        client_id="sim-mot-001",
        proxima_respuesta_lectura=[_PublishInfoFalso(publicado=False)],
    )
    motor = construir_motor_unico(
        codigo_motor="MOT-001",
        device_id="sim-mot-001",
        escenario="normal",
        intervalo_segundos=0.01,
    )
    broker = ConfigBrokerMqtt(host="localhost", port=1883, qos=1)
    publicador = PublicadorMqttMotor(
        motor,
        broker,
        client_factory=lambda _cid: cliente,
        timeout_publicacion_s=0.5,
    )
    generador = GeneradorLecturasMotor(motor, seed=2)

    with caplog.at_level(logging.INFO, logger="simap.simulador.mqtt"):
        publicador.conectar()
        resultado = publicador.publicar(generador.siguiente())
        publicador.desconectar()

    assert resultado is False
    assert "sin confirmación del broker" in caplog.text
    assert "Publicado [QoS" not in caplog.text


def test_ejecutar_simulacion_continua_ante_corte_temporal_de_broker() -> None:
    cliente = _ClientePahoFalso(
        client_id="sim-mot-001",
        proxima_respuesta_lectura=[
            _PublishInfoFalso(error_espera=RuntimeError("The client is not currently connected.")),
            _PublishInfoFalso(publicado=True),
        ],
    )
    motor = construir_motor_unico(
        codigo_motor="MOT-001",
        device_id="sim-mot-001",
        escenario="normal",
        intervalo_segundos=0.01,
    )
    broker = ConfigBrokerMqtt(host="localhost", port=1883, qos=1)
    publicador = PublicadorMqttMotor(motor, broker, client_factory=lambda _cid: cliente)
    generador = GeneradorLecturasMotor(motor, seed=3)

    confirmadas = ejecutar_simulacion([generador], [publicador], cantidad=2)

    assert confirmadas == 1
    assert cliente.desconectado is True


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

    ruta_ejemplo = str(Path(__file__).resolve().parent.parent / "escenarios.example.json")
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


def test_cli_reporta_error_de_configuracion_para_cantidad_cero_y_ca_inexistente(
    caplog: pytest.LogCaptureFixture,
) -> None:
    with caplog.at_level(logging.ERROR, logger="simap.simulador"):
        codigo_cantidad = main(["--dry-run", "--cantidad", "0"])
    assert codigo_cantidad == 2
    assert "Error de configuración" in caplog.text

    caplog.clear()
    with caplog.at_level(logging.ERROR, logger="simap.simulador"):
        codigo_ca = main(
            ["--tls", "--ca-cert", "/no/existe/ca.crt", "--cantidad", "1"]
        )
    assert codigo_ca == 2
    assert "Error de configuración" in caplog.text
    assert "No se encontró el certificado CA" in caplog.text


def test_cli_no_autocarga_env_y_permite_desactivar_tls_con_no_tls(
    tmp_path: Path,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    env_ec2 = tmp_path / ".env"
    env_ec2.write_text(
        "MQTT_HOST=ec2.remoto.simap\nMQTT_PORT=8883\nMQTT_TLS=true\n",
        encoding="utf-8",
    )
    monkeypatch.chdir(tmp_path)
    for var in ("MQTT_HOST", "MQTT_PORT", "MQTT_TLS", "MQTT_CA_CERT"):
        monkeypatch.delenv(var, raising=False)

    brokers_capturados: list[ConfigBrokerMqtt] = []
    from simulador import cli as cli_mod

    clase_original = cli_mod.PublicadorDryRun

    class _DryRunEspia(clase_original):
        def __init__(self, motor: Any, broker: ConfigBrokerMqtt) -> None:
            brokers_capturados.append(broker)
            super().__init__(motor, broker)

    monkeypatch.setattr(cli_mod, "PublicadorDryRun", _DryRunEspia)

    # Sin --env-file no debe redirigir al .env de EC2
    rc_local = main(["--dry-run", "--cantidad", "1", "--intervalo", "0.01"])
    assert rc_local == 0
    assert brokers_capturados[-1].host == "localhost"
    assert brokers_capturados[-1].port == 1883
    assert brokers_capturados[-1].tls is False

    # Con --env-file y --no-tls (caso túnel SSH) debe apagar TLS aunque el .env tenga MQTT_TLS=true
    rc_tunel = main(
        [
            "--env-file",
            str(env_ec2),
            "--host",
            "localhost",
            "--port",
            "18830",
            "--no-tls",
            "--dry-run",
            "--cantidad",
            "1",
            "--intervalo",
            "0.01",
        ]
    )
    assert rc_tunel == 0
    assert brokers_capturados[-1].host == "localhost"
    assert brokers_capturados[-1].port == 18830
    assert brokers_capturados[-1].tls is False
