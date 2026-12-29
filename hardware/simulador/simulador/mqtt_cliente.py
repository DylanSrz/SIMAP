"""Adaptador MQTT (paho-mqtt v2) con QoS 1, LWT, autenticación y TLS para local/EC2."""

from __future__ import annotations

import logging
import ssl
import threading
import time
from collections.abc import Callable
from typing import Any, Protocol

import paho.mqtt.client as mqtt

from .configuracion import ConfigBrokerMqtt
from .generador import GeneradorLecturasMotor
from .modelos import ConfigMotor, LecturaGenerada

LOG = logging.getLogger("simap.simulador.mqtt")


class PublicadorLecturas(Protocol):
    """Puerto de salida para publicar lecturas de un motor simulado."""

    def conectar(self) -> None: ...
    def publicar(self, lectura: LecturaGenerada) -> bool: ...
    def desconectar(self) -> None: ...


def _crear_cliente_paho(client_id: str) -> Any:
    return mqtt.Client(
        callback_api_version=mqtt.CallbackAPIVersion.VERSION2,
        client_id=client_id,
        clean_session=True,
        protocol=mqtt.MQTTv311,
    )


class PublicadorMqttMotor:
    """Publica lecturas y estado LWT de un motor simulado contra Eclipse Mosquitto."""

    def __init__(
        self,
        config_motor: ConfigMotor,
        config_broker: ConfigBrokerMqtt,
        *,
        client_factory: Callable[[str], Any] = _crear_cliente_paho,
        timeout_conexion_s: float = 10.0,
        timeout_publicacion_s: float = 5.0,
    ) -> None:
        self._motor = config_motor
        self._broker = config_broker
        self._timeout_conexion_s = timeout_conexion_s
        self._timeout_publicacion_s = timeout_publicacion_s
        self._conectado_event = threading.Event()
        self._error_conexion: str | None = None
        self._conectado = False
        self._ya_conecto = False
        self._lwt_online_info: Any = None

        self._client = client_factory(config_motor.device_id)
        self._configurar_cliente()

    @property
    def topico_lecturas(self) -> str:
        return self._motor.topico_lecturas(self._broker.topic_prefix)

    @property
    def topico_estado(self) -> str:
        return self._motor.topico_estado()

    def _configurar_cliente(self) -> None:
        self._client.on_connect = self._on_connect
        self._client.on_disconnect = self._on_disconnect

        if hasattr(self._client, "reconnect_delay_set"):
            self._client.reconnect_delay_set(min_delay=1, max_delay=10)

        if self._broker.username is not None:
            self._client.username_pw_set(self._broker.username, self._broker.password)

        if self._broker.tls:
            if self._broker.ca_cert:
                self._client.tls_set(ca_certs=self._broker.ca_cert)
            else:
                self._client.tls_set(tls_version=ssl.PROTOCOL_TLS_CLIENT)
            if self._broker.tls_insecure:
                LOG.warning(
                    "TLS sin verificación de hostname activado (--tls-insecure) para %s; "
                    "úsalo solo con certificados autofirmados de prueba",
                    self._motor.device_id,
                )
                self._client.tls_insecure_set(True)

        if self._broker.habilitar_lwt:
            self._client.will_set(
                self.topico_estado,
                payload="offline",
                qos=self._broker.qos,
                retain=True,
            )

    def _on_connect(
        self,
        _client: Any,
        _userdata: Any,
        _flags: Any,
        reason_code: Any,
        _properties: Any = None,
    ) -> None:
        if getattr(reason_code, "is_failure", False) or (
            isinstance(reason_code, int) and reason_code != 0
        ):
            self._error_conexion = f"El broker rechazó la conexión (código: {reason_code})"
            self._conectado = False
            self._lwt_online_info = None
        else:
            es_reconexion = self._ya_conecto
            self._error_conexion = None
            self._conectado = True
            self._ya_conecto = True

            # Se publica "online" en cada conexión y reconexión automática para
            # sobrescribir el "offline" retenido que el broker dejó por LWT.
            # No se llama wait_for_publish() aquí para no bloquear el hilo de red de paho.
            if self._broker.habilitar_lwt:
                self._lwt_online_info = self._client.publish(
                    self.topico_estado,
                    payload="online",
                    qos=self._broker.qos,
                    retain=True,
                )
            if es_reconexion:
                LOG.info(
                    "Reconexión establecida para %s (%s)%s",
                    self._motor.device_id,
                    self._motor.codigo_motor,
                    "; estado LWT 'online' restaurado" if self._broker.habilitar_lwt else "",
                )
        self._conectado_event.set()

    def _on_disconnect(
        self,
        _client: Any,
        _userdata: Any,
        _disconnect_flags: Any = None,
        reason_code: Any = None,
        _properties: Any = None,
    ) -> None:
        self._conectado = False
        if getattr(reason_code, "is_failure", False) or (
            isinstance(reason_code, int) and reason_code != 0
        ):
            LOG.warning(
                "Desconexión inesperada de %s (código: %s); paho intentará reconectar",
                self._motor.device_id,
                reason_code,
            )

    def conectar(self) -> None:
        self._conectado_event.clear()
        self._error_conexion = None
        self._lwt_online_info = None

        LOG.info(
            "Conectando dispositivo %s (%s) a %s:%d (tls=%s, qos=%d)...",
            self._motor.device_id,
            self._motor.codigo_motor,
            self._broker.host,
            self._broker.port,
            self._broker.tls,
            self._broker.qos,
        )
        self._client.connect(self._broker.host, self._broker.port, keepalive=self._broker.keepalive)
        self._client.loop_start()

        if not self._conectado_event.wait(timeout=self._timeout_conexion_s):
            self._client.loop_stop()
            raise TimeoutError(
                f"Tiempo agotado al conectar '{self._motor.device_id}' con "
                f"{self._broker.host}:{self._broker.port}"
            )

        if self._error_conexion:
            self._client.loop_stop()
            raise ConnectionError(self._error_conexion)

        if self._lwt_online_info is not None:
            try:
                self._lwt_online_info.wait_for_publish(timeout=self._timeout_publicacion_s)
            except (RuntimeError, ValueError, OSError) as exc:
                LOG.warning(
                    "No se pudo confirmar el estado LWT inicial 'online' de %s: %s",
                    self._motor.device_id,
                    exc,
                )

    def publicar(self, lectura: LecturaGenerada) -> bool:
        if not self._conectado:
            LOG.warning(
                "Broker desconectado para %s (%s); se omite lectura (paso=%s) "
                "mientras paho reconecta",
                self._motor.device_id,
                self._motor.codigo_motor,
                lectura.extra.get("paso"),
            )
            return False

        payload = lectura.a_json()
        try:
            info = self._client.publish(
                self.topico_lecturas,
                payload=payload,
                qos=self._broker.qos,
                retain=False,
            )
            rc = getattr(info, "rc", 0)
            if rc != 0:
                LOG.warning(
                    "No se pudo encolar la lectura de %s en %s (rc=%s); se continúa el ciclo",
                    self._motor.device_id,
                    self.topico_lecturas,
                    rc,
                )
                return False

            info.wait_for_publish(timeout=self._timeout_publicacion_s)
        except (RuntimeError, ValueError, OSError) as exc:
            LOG.warning(
                "Error temporal al publicar lectura de %s en %s (%s); "
                "se continúa esperando reconexión",
                self._motor.device_id,
                self.topico_lecturas,
                exc,
            )
            return False

        if not info.is_published():
            LOG.warning(
                "Publicación sin confirmación del broker tras %.1f s para %s en %s; "
                "se continúa el ciclo",
                self._timeout_publicacion_s,
                self._motor.device_id,
                self.topico_lecturas,
            )
            return False

        LOG.info(
            "Publicado [QoS %d] en %s -> %s",
            self._broker.qos,
            self.topico_lecturas,
            payload,
        )
        return True

    def desconectar(self) -> None:
        try:
            if self._conectado and self._broker.habilitar_lwt:
                info = self._client.publish(
                    self.topico_estado,
                    payload="offline",
                    qos=self._broker.qos,
                    retain=True,
                )
                info.wait_for_publish(timeout=self._timeout_publicacion_s)
        except Exception as exc:  # pragma: no cover - cierre defensivo
            LOG.warning("No se pudo publicar estado offline de %s: %s", self._motor.device_id, exc)
        finally:
            try:
                self._client.disconnect()
            finally:
                self._client.loop_stop()
                self._conectado = False


class PublicadorDryRun:
    """Publicador local en consola para validar payloads sin conectarse a Mosquitto."""

    def __init__(self, config_motor: ConfigMotor, config_broker: ConfigBrokerMqtt) -> None:
        self._motor = config_motor
        self._broker = config_broker

    def conectar(self) -> None:
        if self._broker.habilitar_lwt:
            LOG.info(
                "[DRY-RUN] LWT [QoS %d, retain=True] en %s -> online",
                self._broker.qos,
                self._motor.topico_estado(),
            )

    def publicar(self, lectura: LecturaGenerada) -> bool:
        LOG.info(
            "[DRY-RUN] [QoS %d] en %s -> %s",
            self._broker.qos,
            self._motor.topico_lecturas(self._broker.topic_prefix),
            lectura.a_json(),
        )
        return True

    def desconectar(self) -> None:
        if self._broker.habilitar_lwt:
            LOG.info(
                "[DRY-RUN] LWT [QoS %d, retain=True] en %s -> offline",
                self._broker.qos,
                self._motor.topico_estado(),
            )


def ejecutar_simulacion(
    generadores: list[GeneradorLecturasMotor],
    publicadores: list[PublicadorLecturas],
    *,
    cantidad: int | None = None,
    detener_evento: threading.Event | None = None,
) -> int:
    """Ejecuta el ciclo de publicación para uno o varios motores respetando su intervalo.

    Ante cortes cortos del broker, las publicaciones no confirmadas se registran como
    advertencia y el ciclo continúa para permitir la reconexión automática de paho.
    Devuelve el total de lecturas confirmadas por el broker.
    """
    if len(generadores) != len(publicadores):
        raise ValueError("La cantidad de generadores y publicadores debe coincidir")
    if cantidad is not None and cantidad <= 0:
        raise ValueError("cantidad debe ser mayor que 0")

    evento_parada = detener_evento or threading.Event()
    conectados: list[PublicadorLecturas] = []
    total_publicadas = 0
    total_no_confirmadas = 0

    try:
        for publicador in publicadores:
            publicador.conectar()
            conectados.append(publicador)

        ahora_mono = time.monotonic()
        siguiente_envio = [ahora_mono for _ in generadores]
        ciclos_por_motor = [0 for _ in generadores]

        while not evento_parada.is_set():
            activos = [
                i
                for i in range(len(generadores))
                if cantidad is None or ciclos_por_motor[i] < cantidad
            ]
            if not activos:
                break

            idx_proximo = min(activos, key=lambda i: siguiente_envio[i])
            espera = siguiente_envio[idx_proximo] - time.monotonic()
            if espera > 0 and evento_parada.wait(timeout=espera):
                break

            lectura = generadores[idx_proximo].siguiente()
            publicada = publicadores[idx_proximo].publicar(lectura)
            ciclos_por_motor[idx_proximo] += 1
            if publicada:
                total_publicadas += 1
            else:
                total_no_confirmadas += 1

            siguiente_envio[idx_proximo] = (
                time.monotonic() + generadores[idx_proximo].config.intervalo_segundos
            )
    finally:
        for publicador in reversed(conectados):
            publicador.desconectar()

    if total_no_confirmadas > 0:
        LOG.warning(
            "Resumen de cortes temporales: %d lectura(s) no confirmada(s) durante desconexiones",
            total_no_confirmadas,
        )

    return total_publicadas
