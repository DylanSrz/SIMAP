package com.simap.core.infrastructure.jwt;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.simap.core.usuarios.application.EmisorTokenAcceso;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;

@Configuration(proxyBeanMethods = false)
class JwtConfiguracion {

    static final MacAlgorithm ALGORITMO = MacAlgorithm.HS256;
    static final String EMISOR = "simap-core";
    static final String AUDIENCIA = "simap-api";
    static final String PERMISOS = "permisos";
    static final String TOKEN_INVALIDO = "Token de acceso inválido";

    private static final int MINIMO_BYTES_CLAVE = 32;
    private static final String ERROR_SECRETO = "SIMAP_JWT_SECRET debe contener en Base64 una clave de al menos 32 bytes";
    private static final String ERROR_VIGENCIA = "SIMAP_JWT_TTL debe estar entre 1 y 15 minutos en segundos enteros";

    private final SecretKey clave;
    private final Duration vigencia;

    JwtConfiguracion(Environment entorno) {
        clave = leerClave(entorno);
        vigencia = leerVigencia(entorno);
    }

    @Bean
    Clock relojAplicacion() {
        return Clock.systemUTC();
    }

    @Bean
    JwtEncoder codificadorJwt() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(clave));
    }

    @Bean
    EmisorTokenAcceso emisorTokenAcceso(JwtEncoder codificadorJwt, Clock relojAplicacion) {
        return new EmisorTokenAccesoJwt(codificadorJwt, relojAplicacion, vigencia);
    }

    @Bean
    JwtDecoder decodificadorJwt(Clock relojAplicacion) {
        var decodificador = NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(ALGORITMO).build();
        decodificador.setJwtValidator(new ValidadorTokenAccesoJwt(relojAplicacion, vigencia));
        return token -> decodificarSinDetalles(decodificador, token);
    }

    static Jwt decodificarSinDetalles(JwtDecoder decodificador, String token) {
        if (token == null || token.isBlank()) {
            throw new BadJwtException(TOKEN_INVALIDO);
        }
        try {
            return decodificador.decode(token);
        } catch (BadJwtException error) {
            throw new BadJwtException(TOKEN_INVALIDO);
        } catch (JwtException error) {
            // Spring distingue los fallos del decodificador de los rechazos del token.
            throw new JwtException("No se pudo validar el token de acceso");
        }
    }

    private static SecretKey leerClave(Environment entorno) {
        byte[] bytes;
        try {
            String secreto = entorno.getProperty("simap.autenticacion.jwt.secreto");
            bytes = secreto == null ? new byte[0] : Base64.getDecoder().decode(secreto);
        } catch (IllegalArgumentException error) {
            throw new IllegalStateException(ERROR_SECRETO);
        }
        if (bytes.length < MINIMO_BYTES_CLAVE) {
            throw new IllegalStateException(ERROR_SECRETO);
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    private static Duration leerVigencia(Environment entorno) {
        Duration vigencia;
        try {
            vigencia = DurationStyle.detectAndParse(entorno.getRequiredProperty("simap.autenticacion.jwt.vigencia"));
        } catch (IllegalArgumentException | IllegalStateException error) {
            throw new IllegalStateException(ERROR_VIGENCIA);
        }
        if (vigencia.compareTo(Duration.ofMinutes(1)) < 0 || vigencia.compareTo(Duration.ofMinutes(15)) > 0
                || vigencia.getNano() != 0) {
            throw new IllegalStateException(ERROR_VIGENCIA);
        }
        return vigencia;
    }
}
