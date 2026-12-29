"""Punto de entrada para ejecutar `python -m simulador`."""

import sys

from .cli import main

if __name__ == "__main__":
    sys.exit(main())
