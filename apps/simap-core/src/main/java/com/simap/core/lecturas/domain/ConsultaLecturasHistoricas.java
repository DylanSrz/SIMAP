package com.simap.core.lecturas.domain;

import java.time.Instant;

public record ConsultaLecturasHistoricas(
        String codigoInterno,
        Instant desde,
        Instant hasta,
        int pagina,
        int tamano,
        OrdenLecturas orden) {

    public static final int PAGINA_DEFECTO = 0;
    public static final int TAMANO_MIN = 1;
    public static final int TAMANO_DEFECTO = 50;
    public static final int TAMANO_MAX = 200;
    public static final OrdenLecturas ORDEN_DEFECTO = OrdenLecturas.DESC;

    public ConsultaLecturasHistoricas {
        codigoInterno = normalizarCodigoInterno(codigoInterno);
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new IllegalArgumentException(
                    "La fecha 'desde' no puede ser posterior a la fecha 'hasta'");
        }
        if (pagina < 0) {
            throw new IllegalArgumentException("El número de página no puede ser negativo");
        }
        if (tamano < TAMANO_MIN || tamano > TAMANO_MAX) {
            throw new IllegalArgumentException(
                    "El tamaño de página debe estar entre " + TAMANO_MIN + " y " + TAMANO_MAX);
        }
        orden = orden == null ? ORDEN_DEFECTO : orden;
    }

    public static ConsultaLecturasHistoricas conValoresPorDefecto(
            String codigoInterno,
            Instant desde,
            Instant hasta,
            Integer pagina,
            Integer tamano,
            OrdenLecturas orden) {
        return new ConsultaLecturasHistoricas(
                codigoInterno,
                desde,
                hasta,
                pagina == null ? PAGINA_DEFECTO : pagina,
                tamano == null ? TAMANO_DEFECTO : tamano,
                orden == null ? ORDEN_DEFECTO : orden);
    }

    public static String normalizarCodigoInterno(String codigoInterno) {
        if (codigoInterno == null || codigoInterno.isBlank()) {
            throw new IllegalArgumentException("Se requiere el código interno de la máquina");
        }
        String normalizado = codigoInterno.trim();
        if (normalizado.length() > LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR) {
            throw new IllegalArgumentException(
                    "El código interno de la máquina no puede superar "
                            + LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR + " caracteres");
        }
        return normalizado;
    }

    public long offset() {
        return (long) pagina * tamano;
    }
}
