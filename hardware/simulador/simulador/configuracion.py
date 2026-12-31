"""Carga y validación de configuración del broker MQTT y de motores/variables."""

from __future__ import annotations

import json
import os
from collections.abc import Mapping
from dataclasses import dataclass, replace
from pathlib import Path
from typing import Any

from .generador import crear_variables_por_escenario
from .modelos import ConfigMotor, ConfigVariable, Escenario, VariableAfectada

VALORES_VERDADEROS = {"1", "true", "si", "sí", "yes", "on"}
VALORES_FALSOS = {"0", "false", "no", "off", ""}


@dataclass(frozen=True)
class ConfigBrokerMqtt:
    """Parámetros de conexión a Eclipse Mosquitto (local o EC2)."""

    host: str = "localhost"
    port: int = 1883
    username: str | None = None
    password: str | None = None
    tls: bool = False
    ca_cert: str | None = None
    tls_insecure: bool = False
    qos: int = 1
    topic_prefix: str = "simap/maquinas"
    habilitar_lwt: bool = True
    keepalive: int = 30

    def __post_init__(self) -> None:
        host_limpio = self.host.strip() if isinstance(self.host, str) else ""
        if not host_limpio:
            raise ValueError("MQTT host no puede estar vacío")
        object.__setattr__(self, "host", host_limpio)

        if not (1 <= self.port <= 65535):
            raise ValueError(f"Puerto MQTT fuera de rango: {self.port}")
        if self.qos not in (0, 1, 2):
            raise ValueError(f"QoS MQTT no válido: {self.qos} (usa 0, 1 o 2)")
        if self.keepalive <= 0:
            raise ValueError("keepalive MQTT debe ser mayor que 0")

        prefijo = self.topic_prefix.strip().strip("/")
        if not prefijo:
            raise ValueError("topic_prefix no puede estar vacío")
        object.__setattr__(self, "topic_prefix", prefijo)

        if self.ca_cert is not None:
            ca_limpio = self.ca_cert.strip()
            object.__setattr__(self, "ca_cert", ca_limpio or None)

        if self.username is not None and not self.username.strip():
            object.__setattr__(self, "username", None)
        if self.password is not None and self.password == "":
            object.__setattr__(self, "password", None)


def cargar_archivo_env(ruta: Path) -> dict[str, str]:
    """Lee un archivo `.env` sencillo sin dependencias externas."""
    if not ruta.exists():
        raise FileNotFoundError(f"No se encontró el archivo de entorno: {ruta}")

    valores: dict[str, str] = {}
    for numero_linea, linea_cruda in enumerate(ruta.read_text(encoding="utf-8").splitlines(), 1):
        linea = linea_cruda.strip()
        if not linea or linea.startswith("#"):
            continue
        if "=" not in linea:
            raise ValueError(f"Línea {numero_linea} inválida en {ruta}: falta '='")
        clave, valor = linea.split("=", 1)
        clave = clave.strip()
        valor = valor.strip()
        if len(valor) >= 2 and valor[0] == valor[-1] and valor[0] in ("'", '"'):
            valor = valor[1:-1]
        if clave:
            valores[clave] = valor
    return valores


def combinar_entorno(
    ruta_env: Path | None = None,
    entorno_sistema: Mapping[str, str] | None = None,
) -> dict[str, str]:
    """Combina `.env` (si existe) con variables de entorno del sistema (estas tienen prioridad)."""
    resultado: dict[str, str] = {}
    if ruta_env is not None:
        resultado.update(cargar_archivo_env(ruta_env))
    sistema = os.environ if entorno_sistema is None else entorno_sistema
    resultado.update(sistema)
    return resultado


def resolver_config_broker(
    entorno: Mapping[str, str],
    *,
    host: str | None = None,
    port: int | None = None,
    username: str | None = None,
    password: str | None = None,
    tls: bool | None = None,
    ca_cert: str | None = None,
    tls_insecure: bool | None = None,
    qos: int | None = None,
    topic_prefix: str | None = None,
    habilitar_lwt: bool = True,
) -> ConfigBrokerMqtt:
    """Resuelve configuración MQTT aplicando precedencia: CLI > entorno > defecto."""
    tls_final = _parsear_bool(entorno.get("MQTT_TLS", "false"), "MQTT_TLS") if tls is None else tls

    if port is not None:
        port_final = port
    elif entorno.get("MQTT_PORT", "").strip():
        port_final = int(entorno["MQTT_PORT"].strip())
    else:
        port_final = 8883 if tls_final else 1883

    qos_final = qos if qos is not None else int(entorno.get("MQTT_QOS", "1").strip() or "1")
    tls_insecure_final = (
        _parsear_bool(entorno.get("MQTT_TLS_INSECURE", "false"), "MQTT_TLS_INSECURE")
        if tls_insecure is None
        else tls_insecure
    )

    return ConfigBrokerMqtt(
        host=host if host is not None else entorno.get("MQTT_HOST", "localhost"),
        port=port_final,
        username=username if username is not None else entorno.get("MQTT_USERNAME"),
        password=password if password is not None else entorno.get("MQTT_PASSWORD"),
        tls=tls_final,
        ca_cert=ca_cert if ca_cert is not None else entorno.get("MQTT_CA_CERT"),
        tls_insecure=tls_insecure_final,
        qos=qos_final,
        topic_prefix=(
            topic_prefix
            if topic_prefix is not None
            else entorno.get("MQTT_TOPIC_PREFIX", "simap/maquinas")
        ),
        habilitar_lwt=habilitar_lwt,
    )


def cargar_motores_desde_json(
    ruta: Path,
    intervalo_global_override: float | None = None,
) -> list[ConfigMotor]:
    """Carga uno o varios motores con parámetros por variable desde un JSON."""
    if not ruta.exists():
        raise FileNotFoundError(f"No se encontró el archivo de configuración: {ruta}")

    try:
        datos = json.loads(ruta.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        raise ValueError(f"JSON inválido en {ruta}: {exc}") from exc

    if not isinstance(datos, dict):
        raise ValueError("El archivo de configuración debe ser un objeto JSON")

    motores_crudos = datos.get("motores")
    if not isinstance(motores_crudos, list) or not motores_crudos:
        raise ValueError("El archivo de configuración debe incluir una lista no vacía en 'motores'")

    intervalo_archivo = datos.get("intervaloSegundos", 5.0)
    motores: list[ConfigMotor] = []
    dispositivos_vistos: set[str] = set()

    for indice, entrada in enumerate(motores_crudos, start=1):
        if not isinstance(entrada, dict):
            raise ValueError(f"La entrada #{indice} en 'motores' debe ser un objeto JSON")
        motor = _construir_motor_desde_dict(
            entrada,
            intervalo_defecto=intervalo_global_override
            if intervalo_global_override is not None
            else intervalo_archivo,
            forzar_intervalo=intervalo_global_override is not None,
        )
        if motor.device_id in dispositivos_vistos:
            raise ValueError(
                f"deviceId duplicado '{motor.device_id}' en la configuración; "
                "cada motor simulado debe tener un deviceId único (regla de simap-core)"
            )
        dispositivos_vistos.add(motor.device_id)
        motores.append(motor)

    return motores


def construir_motor_unico(
    *,
    codigo_motor: str,
    device_id: str | None = None,
    escenario: str = "normal",
    variable_afectada: str = "ambas",
    intervalo_segundos: float = 5.0,
    solo_temperatura: bool = False,
    solo_humedad: bool = False,
    temp_overrides: Mapping[str, Any] | None = None,
    hum_overrides: Mapping[str, Any] | None = None,
) -> ConfigMotor:
    """Construye la configuración de un motor individual a partir de parámetros CLI."""
    if solo_temperatura and solo_humedad:
        raise ValueError("No se puede activar --solo-temperatura y --solo-humedad al mismo tiempo")

    escenario_enum = Escenario.desde_texto(escenario)
    variable_enum = VariableAfectada.desde_texto(variable_afectada)
    temp_base, hum_base = crear_variables_por_escenario(escenario_enum, variable_enum)

    temp_cfg = _aplicar_overrides_variable(temp_base, temp_overrides or {})
    hum_cfg = _aplicar_overrides_variable(hum_base, hum_overrides or {})

    if solo_temperatura:
        hum_cfg = replace(hum_cfg, habilitada=False)
    if solo_humedad:
        temp_cfg = replace(temp_cfg, habilitada=False)

    return ConfigMotor(
        codigo_motor=codigo_motor,
        device_id=device_id or "",
        escenario=escenario_enum,
        temperatura=temp_cfg,
        humedad=hum_cfg,
        intervalo_segundos=intervalo_segundos,
    )


def _construir_motor_desde_dict(
    entrada: Mapping[str, Any],
    *,
    intervalo_defecto: float,
    forzar_intervalo: bool,
) -> ConfigMotor:
    codigo_motor = entrada.get("codigoMotor")
    if not isinstance(codigo_motor, str) or not codigo_motor.strip():
        raise ValueError("Cada motor en el JSON debe definir 'codigoMotor'")

    escenario = Escenario.desde_texto(str(entrada.get("escenario", "normal")))
    variable_afectada = VariableAfectada.desde_texto(str(entrada.get("variableAfectada", "ambas")))
    temp_preset, hum_preset = crear_variables_por_escenario(escenario, variable_afectada)

    temp_dict = entrada.get("temperatura") or {}
    hum_dict = entrada.get("humedad") or {}
    if not isinstance(temp_dict, Mapping):
        raise ValueError(f"'{codigo_motor}.temperatura' debe ser un objeto JSON")
    if not isinstance(hum_dict, Mapping):
        raise ValueError(f"'{codigo_motor}.humedad' debe ser un objeto JSON")

    temp_cfg = _aplicar_overrides_variable(temp_preset, temp_dict)
    hum_cfg = _aplicar_overrides_variable(hum_preset, hum_dict)

    intervalo = (
        intervalo_defecto
        if forzar_intervalo
        else float(entrada.get("intervaloSegundos", intervalo_defecto))
    )

    extra_fijo = entrada.get("extra") or {}
    if not isinstance(extra_fijo, Mapping):
        raise ValueError(f"'{codigo_motor}.extra' debe ser un objeto JSON")

    return ConfigMotor(
        codigo_motor=codigo_motor,
        device_id=str(entrada.get("deviceId") or ""),
        escenario=escenario,
        temperatura=temp_cfg,
        humedad=hum_cfg,
        intervalo_segundos=intervalo,
        extra_fijo=dict(extra_fijo),
    )


def _aplicar_overrides_variable(
    preset: ConfigVariable,
    overrides: Mapping[str, Any],
) -> ConfigVariable:
    campos_validos = {"habilitada", "base", "pendiente", "objetivo", "ruido", "minimo", "maximo"}
    desconocidos = set(overrides.keys()) - campos_validos
    if desconocidos:
        raise ValueError(
            f"Parámetros de variable no reconocidos: {', '.join(sorted(desconocidos))}"
        )

    actualizaciones: dict[str, Any] = {}
    for clave, valor in overrides.items():
        if valor is None and clave not in ("objetivo", "minimo", "maximo"):
            continue
        if clave == "habilitada":
            if not isinstance(valor, bool):
                raise ValueError("'habilitada' debe ser booleano (true/false)")
            actualizaciones[clave] = valor
        else:
            actualizaciones[clave] = None if valor is None else float(valor)

    return replace(preset, **actualizaciones)


def _parsear_bool(valor: str, nombre: str) -> bool:
    limpio = valor.strip().lower()
    if limpio in VALORES_VERDADEROS:
        return True
    if limpio in VALORES_FALSOS:
        return False
    raise ValueError(f"Valor booleano no válido para {nombre}: '{valor}'")
