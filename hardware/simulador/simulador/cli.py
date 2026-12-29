"""Interfaz de línea de comandos (CLI) para el simulador de lecturas MQTT de SIMAP."""

from __future__ import annotations

import argparse
import logging
import signal
import ssl
import sys
import threading
from collections.abc import Sequence
from pathlib import Path
from typing import Any

from .configuracion import (
    cargar_motores_desde_json,
    combinar_entorno,
    construir_motor_unico,
    resolver_config_broker,
)
from .generador import GeneradorLecturasMotor
from .modelos import ConfigMotor
from .mqtt_cliente import (
    PublicadorDryRun,
    PublicadorLecturas,
    PublicadorMqttMotor,
    ejecutar_simulacion,
)

LOG = logging.getLogger("simap.simulador")


def construir_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="simulador",
        description=(
            "Simulador de lecturas MQTT de SIMAP. Publica temperatura y humedad en "
            "simap/maquinas/<codigo_interno>/lecturas (QoS 1) con el mismo contrato "
            "JSON que el ESP32."
        ),
    )

    origen = parser.add_argument_group("Motores y escenarios")
    origen.add_argument(
        "--config",
        type=Path,
        default=None,
        help="Archivo JSON con uno o varios motores y parámetros por variable.",
    )
    origen.add_argument(
        "--motor",
        default="MOT-001",
        help="Código interno del motor en modo rápido de 1 motor (defecto: MOT-001).",
    )
    origen.add_argument(
        "--device-id",
        default=None,
        help="Identificador único del dispositivo simulado (defecto: sim-<motor>).",
    )
    origen.add_argument(
        "--escenario",
        default="normal",
        help="Escenario del motor: normal, degradacion o falla (defecto: normal).",
    )
    origen.add_argument(
        "--variable-afectada",
        default="ambas",
        help=(
            "En degradacion o falla, qué variable sigue el escenario: "
            "ambas, temperatura o humedad (defecto: ambas)."
        ),
    )
    origen.add_argument(
        "--solo-temperatura",
        action="store_true",
        help="Envía solo temperaturaC (humedadRelativaPct queda en null).",
    )
    origen.add_argument(
        "--solo-humedad",
        action="store_true",
        help="Envía solo humedadRelativaPct (temperaturaC queda en null).",
    )

    temp = parser.add_argument_group("Parámetros de temperatura (°C, modo 1 motor)")
    temp.add_argument("--temp-base", type=float, default=None, help="Temperatura inicial en °C.")
    temp.add_argument(
        "--temp-pendiente",
        type=float,
        default=None,
        help="Incremento/decremento de temperatura en °C por lectura.",
    )
    temp.add_argument(
        "--temp-objetivo",
        type=float,
        default=None,
        help="Límite superior/inferior hacia donde converge la rampa de temperatura.",
    )
    temp.add_argument(
        "--temp-ruido",
        type=float,
        default=None,
        help="Amplitud máxima de variación aleatoria (± °C).",
    )
    temp.add_argument("--temp-min", type=float, default=None, help="Límite mínimo en °C (>= -40).")
    temp.add_argument("--temp-max", type=float, default=None, help="Límite máximo en °C (<= 250).")

    hum = parser.add_argument_group("Parámetros de humedad relativa (%, modo 1 motor)")
    hum.add_argument("--hum-base", type=float, default=None, help="Humedad inicial en %.")
    hum.add_argument(
        "--hum-pendiente",
        type=float,
        default=None,
        help="Incremento/decremento de humedad en % por lectura.",
    )
    hum.add_argument(
        "--hum-objetivo",
        type=float,
        default=None,
        help="Límite hacia donde converge la rampa de humedad.",
    )
    hum.add_argument(
        "--hum-ruido",
        type=float,
        default=None,
        help="Amplitud máxima de variación aleatoria (± %).",
    )
    hum.add_argument("--hum-min", type=float, default=None, help="Límite mínimo en % (>= 0).")
    hum.add_argument("--hum-max", type=float, default=None, help="Límite máximo en % (<= 100).")

    ejecucion = parser.add_argument_group("Control de ejecución")
    ejecucion.add_argument(
        "--intervalo",
        type=float,
        default=None,
        help="Segundos entre lecturas (defecto: 5.0; con --config sobrescribe el archivo).",
    )
    ejecucion.add_argument(
        "--cantidad",
        type=int,
        default=None,
        help=(
            "Número de lecturas por motor antes de finalizar "
            "(omitir para ejecutar continuamente)."
        ),
    )
    ejecucion.add_argument(
        "--seed",
        type=int,
        default=None,
        help="Semilla aleatoria para resultados reproducibles.",
    )
    ejecucion.add_argument(
        "--dry-run",
        action="store_true",
        help="Imprime los mensajes generados sin conectarse a Mosquitto.",
    )

    mqtt_grp = parser.add_argument_group("Conexión MQTT (local o EC2)")
    mqtt_grp.add_argument(
        "--env-file",
        type=Path,
        default=None,
        help="Archivo .env con credenciales/host MQTT (solo se carga si se pasa explícitamente).",
    )
    mqtt_grp.add_argument(
        "--host",
        default=None,
        help="Host o IP de Mosquitto (defecto: localhost).",
    )
    mqtt_grp.add_argument(
        "--port",
        type=int,
        default=None,
        help="Puerto de Mosquitto (defecto: 1883 sin TLS, 8883 con TLS).",
    )
    mqtt_grp.add_argument(
        "--username",
        default=None,
        help="Usuario MQTT (requerido en EC2/AWS).",
    )
    mqtt_grp.add_argument(
        "--password",
        default=None,
        help="Contraseña MQTT (prefiere MQTT_PASSWORD).",
    )
    mqtt_grp.add_argument(
        "--tls",
        action=argparse.BooleanOptionalAction,
        default=None,
        help="Activa o desactiva TLS (--tls / --no-tls) para la conexión MQTT.",
    )
    mqtt_grp.add_argument(
        "--ca-cert",
        default=None,
        help="Ruta al certificado CA para validar el broker TLS.",
    )
    mqtt_grp.add_argument(
        "--tls-insecure",
        action=argparse.BooleanOptionalAction,
        default=None,
        help=(
            "Activa o desactiva la omisión de verificación de hostname TLS "
            "(solo pruebas con certificado autofirmado)."
        ),
    )
    mqtt_grp.add_argument(
        "--qos",
        type=int,
        choices=(0, 1, 2),
        default=None,
        help="Nivel QoS de publicación (defecto: 1, requerido por contrato SIMAP).",
    )
    mqtt_grp.add_argument(
        "--topic-prefix",
        default=None,
        help="Prefijo del tópico de lecturas (defecto: simap/maquinas).",
    )
    mqtt_grp.add_argument(
        "--sin-lwt",
        action="store_true",
        help="No publica mensajes online/offline en simap/dispositivos/<deviceId>/estado.",
    )

    return parser


def _recoger_overrides(args: argparse.Namespace, prefijo: str) -> dict[str, Any]:
    mapa = {
        "base": getattr(args, f"{prefijo}_base"),
        "pendiente": getattr(args, f"{prefijo}_pendiente"),
        "objetivo": getattr(args, f"{prefijo}_objetivo"),
        "ruido": getattr(args, f"{prefijo}_ruido"),
        "minimo": getattr(args, f"{prefijo}_min"),
        "maximo": getattr(args, f"{prefijo}_max"),
    }
    return {clave: valor for clave, valor in mapa.items() if valor is not None}


def _resolver_motores(args: argparse.Namespace) -> list[ConfigMotor]:
    if args.config is not None:
        return cargar_motores_desde_json(args.config, intervalo_global_override=args.intervalo)

    return [
        construir_motor_unico(
            codigo_motor=args.motor,
            device_id=args.device_id,
            escenario=args.escenario,
            variable_afectada=args.variable_afectada,
            intervalo_segundos=5.0 if args.intervalo is None else args.intervalo,
            solo_temperatura=args.solo_temperatura,
            solo_humedad=args.solo_humedad,
            temp_overrides=_recoger_overrides(args, "temp"),
            hum_overrides=_recoger_overrides(args, "hum"),
        )
    ]


def main(argv: Sequence[str] | None = None) -> int:
    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s [%(levelname)s] %(message)s",
        datefmt="%H:%M:%S",
    )

    parser = construir_parser()
    args = parser.parse_args(argv)

    try:
        if args.cantidad is not None and args.cantidad <= 0:
            raise ValueError("--cantidad debe ser mayor que 0")

        entorno = combinar_entorno(ruta_env=args.env_file)
        config_broker = resolver_config_broker(
            entorno,
            host=args.host,
            port=args.port,
            username=args.username,
            password=args.password,
            tls=args.tls,
            ca_cert=args.ca_cert,
            tls_insecure=args.tls_insecure,
            qos=args.qos,
            topic_prefix=args.topic_prefix,
            habilitar_lwt=not args.sin_lwt,
        )
        if config_broker.tls and config_broker.ca_cert:
            ruta_ca = Path(config_broker.ca_cert)
            if not ruta_ca.is_file():
                raise FileNotFoundError(f"No se encontró el certificado CA: {ruta_ca}")

        motores = _resolver_motores(args)
        publicadores: list[PublicadorLecturas] = [
            PublicadorDryRun(motor, config_broker)
            if args.dry_run
            else PublicadorMqttMotor(motor, config_broker)
            for motor in motores
        ]
    except (ValueError, FileNotFoundError, ssl.SSLError) as exc:
        LOG.error("Error de configuración: %s", exc)
        return 2

    detener_evento = threading.Event()

    def _manejar_senal(_signum: int, _frame: Any) -> None:
        LOG.info("Señal de detención recibida. Cerrando simulador ordenadamente...")
        detener_evento.set()

    signal.signal(signal.SIGINT, _manejar_senal)
    if hasattr(signal, "SIGTERM"):
        signal.signal(signal.SIGTERM, _manejar_senal)

    generadores = [
        GeneradorLecturasMotor(
            motor,
            seed=None if args.seed is None else args.seed + indice,
        )
        for indice, motor in enumerate(motores)
    ]

    esquema = "mqtts" if config_broker.tls else "mqtt"
    LOG.info(
        "Iniciando simulador SIMAP con %d motor(es) (modo=%s, qos=%d)",
        len(motores),
        "dry-run" if args.dry_run else f"{esquema}://{config_broker.host}:{config_broker.port}",
        config_broker.qos,
    )

    try:
        total = ejecutar_simulacion(
            generadores,
            publicadores,
            cantidad=args.cantidad,
            detener_evento=detener_evento,
        )
        LOG.info("Simulador finalizado. Total de lecturas enviadas: %d", total)
        return 0
    except KeyboardInterrupt:
        LOG.info("Simulador detenido por el usuario.")
        return 0
    except (ConnectionError, TimeoutError, OSError) as exc:
        LOG.error("Error de conexión con el broker MQTT: %s", exc)
        return 1


if __name__ == "__main__":
    sys.exit(main())
