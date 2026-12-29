package com.simap.core.usuarios.domain;

import java.util.Locale;

public final class NormalizacionCorreo {

    private NormalizacionCorreo() {}

    public static String normalizar(String correo) {
        // Guardar y buscar el correo debe dar el mismo resultado en cualquier región.
        return correo == null ? null : correo.toLowerCase(Locale.ROOT);
    }
}
