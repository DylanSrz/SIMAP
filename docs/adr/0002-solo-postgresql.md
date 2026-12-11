# ADR 0002: Un solo motor de base de datos (PostgreSQL)

- Estado: aceptada
- Fecha: 2026-12-10

## Contexto

Se propuso una base NoSQL para lecturas de sensores y auditoría, por sus campos variables y su volumen.

## Decisión

Usar solo PostgreSQL:

- Columnas JSONB para los campos variables de lecturas y del detalle de auditoría.
- Auditoría en un esquema propio, solo con inserciones e índice por entidad y fecha.
- Si el volumen crece: particionamiento nativo por mes y archivo de lo antiguo en S3.

## Consecuencias

- Una sola instancia que desplegar, respaldar y configurar (cabe en la capa gratuita de AWS).
- La demo no supera unas 100.000 filas; PostgreSQL maneja millones sin problema.
- El modelo relacional se mantiene en 3FN, como pide el enunciado.
