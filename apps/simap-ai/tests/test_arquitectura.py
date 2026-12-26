"""Pruebas de arquitectura hexagonal: las dependencias siempre apuntan hacia adentro."""

import ast
from pathlib import Path

RAIZ_PAQUETE = Path(__file__).resolve().parents[1] / "src" / "simap_ai"

FRAMEWORKS_PROHIBIDOS = {"fastapi", "starlette", "pydantic", "httpx", "uvicorn", "openai"}


def _extraer_imports(archivo: Path) -> set[str]:
    arbol = ast.parse(archivo.read_text(encoding="utf-8"), filename=str(archivo))
    imports: set[str] = set()
    for nodo in ast.walk(arbol):
        if isinstance(nodo, ast.Import):
            for alias in nodo.names:
                imports.add(alias.name)
        elif isinstance(nodo, ast.ImportFrom) and nodo.module:
            imports.add(nodo.module)
    return imports


def _archivos_python(capa: str) -> list[Path]:
    directorio = RAIZ_PAQUETE / capa
    return sorted(directorio.rglob("*.py"))


def test_dominio_no_importa_capas_externas_ni_frameworks() -> None:
    archivos = _archivos_python("domain")
    assert archivos, "Debe existir al menos un módulo en domain/"

    prohibidos = FRAMEWORKS_PROHIBIDOS | {"simap_ai.application", "simap_ai.infrastructure"}
    for archivo in archivos:
        for modulo in _extraer_imports(archivo):
            raiz = modulo.split(".")[0]
            assert raiz not in FRAMEWORKS_PROHIBIDOS, (
                f"{archivo.name} en domain no puede importar el framework '{modulo}'"
            )
            assert not any(
                modulo == p or modulo.startswith(f"{p}.") for p in prohibidos
            ), f"{archivo.name} en domain no puede importar '{modulo}'"


def test_aplicacion_no_importa_infraestructura_ni_frameworks() -> None:
    archivos = _archivos_python("application")
    assert archivos, "Debe existir al menos un módulo en application/"

    for archivo in archivos:
        for modulo in _extraer_imports(archivo):
            raiz = modulo.split(".")[0]
            assert raiz not in FRAMEWORKS_PROHIBIDOS, (
                f"{archivo.name} en application no puede importar el framework '{modulo}'"
            )
            assert modulo != "simap_ai.infrastructure" and not modulo.startswith(
                "simap_ai.infrastructure."
            ), f"{archivo.name} en application no puede importar '{modulo}'"
