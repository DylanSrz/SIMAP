package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.VerificadorContrasena;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

@Component
class VerificadorContrasenaBCrypt implements VerificadorContrasena {

    private static final int MAXIMO_BYTES = 72;
    private static final int COSTE_MAXIMO = 12;
    private static final String ENTRADA_FICTICIA = "entrada-ficticia";
    static final String HASH_FICTICIO = "$2a$12$4By4h6fyBTSPn/I9KyUj5eIjqIpJ8Y2uMWKUvkVThY9U2OFMs37US";
    // Los caracteres finales de la sal y del hash tienen bits de relleno fijos.
    private static final Pattern FORMATO = Pattern.compile(
            "\\$2[aby]\\$(\\d{2})\\$[./A-Za-z0-9]{21}[.Oeu][./A-Za-z0-9]{30}[.CGKOSWaeimquy26]");

    private final BCryptPasswordEncoder codificador = new BCryptPasswordEncoder(COSTE_MAXIMO);

    @Override
    public boolean verificar(String contrasena, String contrasenaHash) {
        boolean entradaUtilizable = esEntradaUtilizable(contrasena);
        if (entradaUtilizable && esHashUtilizable(contrasenaHash)) {
            return codificador.matches(contrasena, contrasenaHash);
        }

        codificador.matches(entradaUtilizable ? contrasena : ENTRADA_FICTICIA, HASH_FICTICIO);
        return false;
    }

    private static boolean esEntradaUtilizable(String contrasena) {
        return contrasena != null && !contrasena.isEmpty() && contrasena.length() <= MAXIMO_BYTES
                && StandardCharsets.UTF_8.newEncoder().canEncode(contrasena)
                && contrasena.getBytes(StandardCharsets.UTF_8).length <= MAXIMO_BYTES;
    }

    private static boolean esHashUtilizable(String hash) {
        if (hash == null || HASH_FICTICIO.equals(hash)) {
            return false;
        }
        var formato = FORMATO.matcher(hash);
        if (!formato.matches()) {
            return false;
        }
        int coste = Integer.parseInt(formato.group(1));
        return coste >= 4 && coste <= COSTE_MAXIMO;
    }
}
