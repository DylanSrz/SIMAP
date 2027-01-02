package com.simap.core.usuarios.application;

public final class EntradaRolInvalidaException extends IllegalArgumentException {

    EntradaRolInvalidaException(String mensaje) {
        super(mensaje);
    }

    EntradaRolInvalidaException(IllegalArgumentException causa) {
        super(causa.getMessage(), causa);
    }
}
