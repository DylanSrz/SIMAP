package com.simap.core.areas.application;

/**
 * Indica que los datos recibidos por el caso de uso no son válidos.
 */
public final class EntradaAreaInvalidaException extends IllegalArgumentException {

    EntradaAreaInvalidaException(String mensaje) {
        super(mensaje);
    }

    EntradaAreaInvalidaException(IllegalArgumentException causa) {
        super(causa.getMessage(), causa);
    }
}
