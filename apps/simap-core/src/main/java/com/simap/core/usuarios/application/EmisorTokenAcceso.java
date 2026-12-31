package com.simap.core.usuarios.application;

import java.util.Set;

public interface EmisorTokenAcceso {

    /** Emite el token con su expiración. Los fallos operativos se propagan sin datos sensibles. */
    AutenticarUsuario.TokenAcceso emitir(long usuarioId, Set<String> permisos);
}
