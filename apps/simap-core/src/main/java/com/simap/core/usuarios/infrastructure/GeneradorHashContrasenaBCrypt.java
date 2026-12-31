package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.GeneradorHashContrasena;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
class GeneradorHashContrasenaBCrypt implements GeneradorHashContrasena {

    // BCrypt incorpora al hash una sal nueva por contraseña y el coste necesario para verificarla.
    private static final int COSTE = 12; // Provisional hasta medirlo en el entorno de despliegue.

    private final BCryptPasswordEncoder codificador = new BCryptPasswordEncoder(COSTE);

    @Override
    public String generar(String contrasena) {
        try {
            return codificador.encode(contrasena);
        } catch (RuntimeException error) {
            // Omitimos la causa original para que el error sea seguro incluso si se registra.
            throw new IllegalStateException("No se pudo generar el hash de la contraseña");
        }
    }
}
