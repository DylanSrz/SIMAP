package com.simap.core.lecturas.domain;

import java.util.Locale;

public enum OrdenLecturas {
    ASC,
    DESC;

    public static OrdenLecturas desdeTexto(String valor) {
        if (valor == null || valor.isBlank()) {
            return DESC;
        }
        String normalizado = valor.trim().toUpperCase(Locale.ROOT);
        return switch (normalizado) {
            case "ASC" -> ASC;
            case "DESC" -> DESC;
            default -> throw new IllegalArgumentException(
                    "El orden de lectura no es válido: '" + valor + "'. Valores permitidos: ASC o DESC");
        };
    }
}
