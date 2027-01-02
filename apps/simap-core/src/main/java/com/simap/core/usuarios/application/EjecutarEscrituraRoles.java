package com.simap.core.usuarios.application;

import java.util.function.Supplier;

public interface EjecutarEscrituraRoles {

    /**
     * Ejecuta las lecturas, escrituras y validaciones de la operación en una misma transacción,
     * con reversión si la operación falla.
     * Serializa desde antes de la primera lectura hasta el fin de la transacción todas las
     * escrituras de roles y las que puedan cambiar las asociaciones o la actividad de sus usuarios.
     * Cada escritor debe leer los cambios confirmados por quienes lo precedieron y verificar que
     * siga existiendo un gestor activo antes de confirmar.
     */
    <T> T ejecutar(Supplier<T> operacion);
}
