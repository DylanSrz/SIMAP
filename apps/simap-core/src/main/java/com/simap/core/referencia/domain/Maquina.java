package com.simap.core.referencia.domain;

public record Maquina(String codigo, int cantidadManuales) {

    public Maquina {
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException("Se requiere el código de la máquina");
        }
        if (cantidadManuales < 0) {
            throw new IllegalArgumentException("La cantidad de manuales no puede ser negativa");
        }
    }

    public boolean cumpleRequisitoDeManual() {
        return cantidadManuales > 0;
    }
}
