package com.simap.core.mantenimientos.domain;

import java.util.List;

public class CierreOrdenInvalidoException extends RuntimeException {

    private final List<String> incumplimientos;

    public CierreOrdenInvalidoException(List<String> incumplimientos) {
        super("No se puede finalizar la orden: " + String.join("; ", validarNoVacia(incumplimientos)));
        this.incumplimientos = List.copyOf(incumplimientos);
    }

    public List<String> incumplimientos() {
        return incumplimientos;
    }

    private static List<String> validarNoVacia(List<String> incumplimientos) {
        if (incumplimientos == null || incumplimientos.isEmpty()) {
            throw new IllegalArgumentException("Se requiere al menos un incumplimiento para describir el error de cierre");
        }
        return incumplimientos;
    }
}
