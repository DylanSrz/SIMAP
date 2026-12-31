package com.simap.core.usuarios.application;

public interface VerificadorContrasena {

    /**
     * Comprueba la contraseña tal como llegó. Ante una contraseña o un hash ausente o no utilizable,
     * realiza un trabajo comparable y devuelve false. Los fallos operativos se propagan sin datos sensibles.
     */
    boolean verificar(String contrasena, String contrasenaHash);
}
