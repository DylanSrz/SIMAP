package com.simap.core.mantenimientos.domain;

public class TransicionEstadoInvalidaException extends RuntimeException {

    private final EstadoOrden estadoActual;
    private final EstadoOrden estadoDestino;

    public TransicionEstadoInvalidaException(EstadoOrden estadoActual, EstadoOrden estadoDestino) {
        super("No se puede pasar la orden de " + estadoActual + " a " + estadoDestino);
        this.estadoActual = estadoActual;
        this.estadoDestino = estadoDestino;
    }

    public EstadoOrden estadoActual() {
        return estadoActual;
    }

    public EstadoOrden estadoDestino() {
        return estadoDestino;
    }
}
