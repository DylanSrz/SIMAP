-- HU #34: unicidad global del nombre y almacenamiento de nombres y códigos normalizados.
-- El bloqueo protege la comprobación y la normalización hasta que se instalen las garantías.
LOCK TABLE area IN ACCESS EXCLUSIVE MODE;

DO $$
DECLARE
    espacios CONSTANT text := U&'\0009\000A\000B\000C\000D\0020\0085\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000';
    conflicto record;
BEGIN
    WITH areas_normalizadas AS (
        SELECT id, btrim(nombre, espacios) AS nombre, btrim(codigo, espacios) AS codigo
        FROM area
    ), claves AS (
        SELECT id, 'nombre' AS campo, lower(nombre COLLATE pg_catalog."und-x-icu") COLLATE pg_catalog."C" AS clave
        FROM areas_normalizadas
        UNION ALL
        SELECT id, 'código', codigo COLLATE pg_catalog."C"
        FROM areas_normalizadas
    )
    SELECT campo, clave, array_agg(id ORDER BY id) AS ids
    INTO conflicto
    FROM claves
    GROUP BY campo, clave
    HAVING clave = '' OR count(*) > 1
    ORDER BY min(id), campo
    LIMIT 1;

    IF FOUND THEN
        RAISE EXCEPTION 'La normalización de áreas encontró un % vacío o duplicado', conflicto.campo
            USING DETAIL = format('Clave normalizada: %L. Identificadores: %s.', conflicto.clave, conflicto.ids);
    END IF;

    UPDATE area
    SET nombre = btrim(nombre, espacios),
        codigo = btrim(codigo, espacios)
    WHERE nombre COLLATE pg_catalog."C" <> btrim(nombre, espacios)
       OR codigo COLLATE pg_catalog."C" <> btrim(codigo, espacios);
END;
$$;

-- La lista reproduce White_Space de Java con UNICODE_CHARACTER_CLASS.
ALTER TABLE area
    ADD CONSTRAINT ck_area_nombre_normalizado CHECK (
        nombre COLLATE pg_catalog."C" <> ''
        AND nombre COLLATE pg_catalog."C" = btrim(nombre, U&'\0009\000A\000B\000C\000D\0020\0085\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000')
    ),
    ADD CONSTRAINT ck_area_codigo_normalizado CHECK (
        codigo COLLATE pg_catalog."C" <> ''
        AND codigo COLLATE pg_catalog."C" = btrim(codigo, U&'\0009\000A\000B\000C\000D\0020\0085\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000')
    );

-- ICU raíz convierte a minúsculas. La comparación binaria conserva las diferencias de acentos.
CREATE UNIQUE INDEX uq_area_nombre_sin_mayusculas
    ON area ((lower(nombre COLLATE pg_catalog."und-x-icu")) COLLATE pg_catalog."C");
