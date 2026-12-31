package com.simap.core.infrastructure.jwt;

import com.simap.core.usuarios.application.AutenticarUsuario.TokenAcceso;
import com.simap.core.usuarios.application.EmisorTokenAcceso;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtEncodingException;

import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import static com.simap.core.infrastructure.jwt.JwtConfiguracion.ALGORITMO;
import static com.simap.core.infrastructure.jwt.JwtConfiguracion.AUDIENCIA;
import static com.simap.core.infrastructure.jwt.JwtConfiguracion.EMISOR;
import static com.simap.core.infrastructure.jwt.JwtConfiguracion.PERMISOS;

class EmisorTokenAccesoJwt implements EmisorTokenAcceso {

    private final JwtEncoder codificador;
    private final Clock reloj;
    private final Duration vigencia;

    EmisorTokenAccesoJwt(JwtEncoder codificador, Clock reloj, Duration vigencia) {
        this.codificador = codificador;
        this.reloj = reloj;
        this.vigencia = vigencia;
    }

    @Override
    public TokenAcceso emitir(long usuarioId, Set<String> permisos) {
        var emitidoEn = reloj.instant().truncatedTo(ChronoUnit.SECONDS);
        var expiraEn = emitidoEn.plus(vigencia);
        var claims = JwtClaimsSet.builder()
                .subject(Long.toString(usuarioId))
                .issuer(EMISOR)
                .audience(List.of(AUDIENCIA))
                .issuedAt(emitidoEn)
                .expiresAt(expiraEn)
                .claim(PERMISOS, List.copyOf(permisos))
                .build();

        try {
            var token = codificador.encode(JwtEncoderParameters.from(JwsHeader.with(ALGORITMO).build(), claims));
            return new TokenAcceso(token.getTokenValue(), expiraEn);
        } catch (JwtEncodingException error) {
            throw new IllegalStateException("No se pudo emitir el token de acceso");
        }
    }
}
