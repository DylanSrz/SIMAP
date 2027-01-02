# /// script
# requires-python = ">=3.12"
# dependencies = ["boto3[crt]>=1.41"]
# ///
"""Comprueba el bucket de SIMAP como lo usaría el navegador: solo con URLs firmadas.

Uso: uv run infra/aws/probar_urls_firmadas.py <bucket> [--perfil simap] [--origen http://localhost:4200]
"""

import argparse
import sys
import time
import urllib.error
import urllib.request
import uuid
from datetime import UTC, datetime, timedelta
from unittest.mock import patch

import boto3
from botocore.config import Config

REGION = "us-east-2"
CONTENIDO = b"%PDF-1.4 archivo de prueba de SIMAP"
TIPO = "application/pdf"


def pedir(url, metodo="GET", datos=None, encabezados=None):
    """Hace la petición sin credenciales de AWS y devuelve (estado, cuerpo, encabezados)."""
    peticion = urllib.request.Request(url, data=datos, method=metodo, headers=encabezados or {})
    try:
        with urllib.request.urlopen(peticion, timeout=30) as respuesta:
            return respuesta.status, respuesta.read(), respuesta.headers
    except urllib.error.HTTPError as error:
        return error.code, error.read(), error.headers


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("bucket")
    parser.add_argument("--perfil", default="simap")
    parser.add_argument("--origen", default="http://localhost:4200")
    args = parser.parse_args()

    s3 = boto3.Session(profile_name=args.perfil).client(
        "s3",
        region_name=REGION,
        # Con el endpoint regional la URL apunta directo al bucket, sin redirecciones.
        endpoint_url=f"https://s3.{REGION}.amazonaws.com",
        config=Config(signature_version="s3v4", s3={"addressing_style": "virtual"}),
    )
    clave = f"pruebas/{uuid.uuid4()}.pdf"
    objeto = {"Bucket": args.bucket, "Key": clave}
    fallos = 0

    def comprobar(nombre, correcto, detalle):
        nonlocal fallos
        fallos += not correcto
        print(f"{'OK   ' if correcto else 'FALLA'} {nombre} ({detalle})")

    def descarga_firmada_hace(minutos):
        """URL válida por una hora, firmada con una fecha pasada para no tener que esperar."""
        momento = datetime.now(UTC) - timedelta(minutes=minutos)
        # Con boto3[crt], la firma toma la hora de este módulo.
        with patch("botocore.crt.auth.get_current_datetime", return_value=momento):
            return s3.generate_presigned_url("get_object", Params=objeto, ExpiresIn=3600)

    def preflight(origen):
        """Pregunta previa (OPTIONS) que hace el navegador antes de un PUT a otro dominio."""
        return pedir(
            url_subida,
            "OPTIONS",
            encabezados={
                "Origin": origen,
                "Access-Control-Request-Method": "PUT",
                "Access-Control-Request-Headers": "content-type,if-none-match",
            },
        )

    try:
        # El tipo y If-None-Match quedan dentro de la firma: el navegador debe enviarlos igual.
        url_subida = s3.generate_presigned_url(
            "put_object",
            Params={**objeto, "ContentType": TIPO, "IfNoneMatch": "*"},
            ExpiresIn=300,
        )
        firmados = {"Content-Type": TIPO, "If-None-Match": "*"}

        otro_tipo = {**firmados, "Content-Type": "text/html"}
        estado, _, _ = pedir(url_subida, "PUT", CONTENIDO, otro_tipo)
        comprobar("Rechaza subir con otro tipo de archivo", estado == 403, estado)

        estado, _, _ = pedir(url_subida, "PUT", CONTENIDO, {"Content-Type": TIPO})
        comprobar("Rechaza subir sin If-None-Match", estado == 403, estado)

        estado, _, _ = pedir(url_subida, "PUT", CONTENIDO, firmados)
        comprobar("Sube con URL firmada", estado == 200, estado)

        estado, _, _ = pedir(url_subida, "PUT", b"otro contenido", firmados)
        comprobar("Rechaza sobrescribir con la misma URL", estado == 412, estado)

        url_descarga = s3.generate_presigned_url("get_object", Params=objeto, ExpiresIn=300)
        estado, cuerpo, _ = pedir(url_descarga)
        comprobar("Descarga el mismo contenido", estado == 200 and cuerpo == CONTENIDO, estado)

        estado, _, _ = pedir(url_descarga.split("?")[0])
        comprobar("Rechaza la descarga sin firma", estado == 403, estado)

        url_corta = s3.generate_presigned_url("get_object", Params=objeto, ExpiresIn=2)
        time.sleep(5)
        estado, cuerpo, _ = pedir(url_corta)
        comprobar(
            "Rechaza una URL vencida", estado == 403 and b"expired" in cuerpo.lower(), estado
        )

        # Las dos URLs valen una hora: lo que cambia es el tope de la política del bucket.
        estado, _, _ = pedir(descarga_firmada_hace(minutos=9))
        comprobar("Acepta una URL firmada hace 9 minutos", estado == 200, estado)

        estado, cuerpo, _ = pedir(descarga_firmada_hace(minutos=11))
        comprobar(
            "Rechaza una URL firmada hace 11 minutos",
            estado == 403 and b"AccessDenied" in cuerpo,
            estado,
        )

        estado, _, encabezados = preflight(args.origen)
        permitido = encabezados.get("Access-Control-Allow-Origin") == args.origen
        comprobar(f"CORS acepta {args.origen}", estado == 200 and permitido, estado)

        estado, _, encabezados = preflight("https://otro-sitio.example")
        permitido = "Access-Control-Allow-Origin" in encabezados
        comprobar("CORS rechaza otro origen", estado == 403 and not permitido, estado)
    finally:
        # El bucket guarda versiones: se borran todas para no dejar rastro de la prueba.
        versiones = s3.list_object_versions(Bucket=args.bucket, Prefix=clave)
        for version in versiones.get("Versions", []):
            s3.delete_object(**objeto, VersionId=version["VersionId"])

    print("\nTodo correcto" if not fallos else f"\n{fallos} comprobaciones fallaron")
    return 1 if fallos else 0


if __name__ == "__main__":
    sys.exit(main())
