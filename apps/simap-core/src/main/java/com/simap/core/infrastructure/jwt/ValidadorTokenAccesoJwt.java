package com.simap.core.infrastructure.jwt;

import com.nimbusds.jwt.SignedJWT;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.simap.core.infrastructure.jwt.JwtConfiguracion.AUDIENCIA;
import static com.simap.core.infrastructure.jwt.JwtConfiguracion.EMISOR;
import static com.simap.core.infrastructure.jwt.JwtConfiguracion.PERMISOS;
import static com.simap.core.infrastructure.jwt.JwtConfiguracion.TOKEN_INVALIDO;

class ValidadorTokenAccesoJwt implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error ERROR = new OAuth2Error("invalid_token", TOKEN_INVALIDO, null);

    private final Clock reloj;
    private final Duration vigencia;

    ValidadorTokenAccesoJwt(Clock reloj, Duration vigencia) {
        this.reloj = reloj;
        this.vigencia = vigencia;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        try {
            // Revisamos los valores firmados para detectar tipos y fechas que Nimbus puede convertir.
            var claims = SignedJWT.parse(jwt.getTokenValue()).getPayload().toJSONObject();
            if (claims != null && EMISOR.equals(claims.get("iss"))
                    && esAudienciaValida(claims.get("aud"))
                    && claims.get("sub") instanceof String sujeto && esSujetoValido(sujeto)
                    && sonPermisosValidos(claims.get(PERMISOS))
                    && sonFechasValidas(jwt, claims)) {
                return OAuth2TokenValidatorResult.success();
            }
        } catch (ParseException error) {
            return OAuth2TokenValidatorResult.failure(ERROR);
        }
        return OAuth2TokenValidatorResult.failure(ERROR);
    }

    private static boolean esAudienciaValida(Object audiencia) {
        return AUDIENCIA.equals(audiencia) || List.of(AUDIENCIA).equals(audiencia);
    }

    private static boolean esSujetoValido(String sujeto) {
        try {
            long id = Long.parseLong(sujeto);
            return id > 0 && Long.toString(id).equals(sujeto);
        } catch (NumberFormatException error) {
            return false;
        }
    }

    private static boolean sonPermisosValidos(Object permisos) {
        return permisos instanceof List<?> codigos
                && codigos.stream().allMatch(codigo -> codigo instanceof String texto && !texto.isBlank());
    }

    private boolean sonFechasValidas(Jwt jwt, Map<String, Object> claims) {
        Instant emitidoEn = jwt.getIssuedAt();
        Instant expiraEn = jwt.getExpiresAt();
        Instant noAntesDe = jwt.getNotBefore();
        Instant ahora = reloj.instant();
        return emitidoEn != null && expiraEn != null
                && !emitidoEn.isAfter(ahora) && ahora.isBefore(expiraEn)
                && emitidoEn.isBefore(expiraEn) && !expiraEn.isAfter(emitidoEn.plus(vigencia))
                && esFechaExacta(claims.get("iat"), emitidoEn) && esFechaExacta(claims.get("exp"), expiraEn)
                && (!claims.containsKey("nbf") || (noAntesDe != null && !ahora.isBefore(noAntesDe)
                        && noAntesDe.isBefore(expiraEn) && esFechaExacta(claims.get("nbf"), noAntesDe)));
    }

    private static boolean esFechaExacta(Object valor, Instant instante) {
        return valor instanceof Long segundos && segundos == instante.getEpochSecond();
    }
}
