package com.simap.core.usuarios.application;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public interface AutenticarUsuario {

    /** Devuelve un resultado vacío ante cualquier rechazo de credenciales. Los fallos operativos se propagan. */
    Optional<TokenAcceso> autenticar(Credenciales credenciales);

    record Credenciales(String correo, String contrasena) {

        @Override
        public String toString() {
            return "Credenciales[datos reservados]";
        }
    }

    record TokenAcceso(String valor, Instant expiraEn) {

        public TokenAcceso {
            Objects.requireNonNull(valor, "Se requiere el token de acceso");
            Objects.requireNonNull(expiraEn, "Se requiere la expiración del token de acceso");
        }

        @Override
        public String toString() {
            return "TokenAcceso[expiraEn=" + expiraEn + "]";
        }
    }
}
