package com.simap.core.areas.application;

/**
 * Indica que el estado del área padre impide crear la subárea.
 */
public final class AreaPadreInactivaException extends RuntimeException {

    public AreaPadreInactivaException() {
        super("No se puede crear una subárea bajo un área padre inactiva.");
    }
}
