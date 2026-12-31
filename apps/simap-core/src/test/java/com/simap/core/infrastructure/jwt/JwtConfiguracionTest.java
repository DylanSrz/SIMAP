package com.simap.core.infrastructure.jwt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;
import static org.springframework.core.env.StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME;

class JwtConfiguracionTest {

    private static final String SECRETO_PRUEBA = claveBase64(32);
    private static final String ERROR_SECRETO =
            "SIMAP_JWT_SECRET debe contener en Base64 una clave de al menos 32 bytes";
    private static final String ERROR_VIGENCIA =
            "SIMAP_JWT_TTL debe estar entre 1 y 15 minutos en segundos enteros";
    private static final Instant AHORA = Instant.parse("2026-12-31T15:00:00Z");

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withInitializer(aplicacion -> {
                var fuentes = aplicacion.getEnvironment().getPropertySources();
                fuentes.remove(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                fuentes.remove(SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                new ConfigDataApplicationContextInitializer().initialize(aplicacion);
            })
            .withUserConfiguration(JwtConfiguracion.class);

    @Test
    void fallaSiFaltaElSecreto() {
        contexto.run(aplicacion -> assertThat(aplicacion).hasFailed().getFailure()
                .hasRootCauseMessage(ERROR_SECRETO));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "base64-invalido!?"})
    void fallaConUnSecretoVacioOMalformadoSinIncluirElValor(String secreto) {
        contexto.withPropertyValues("SIMAP_JWT_SECRET=" + secreto)
                .run(aplicacion -> assertThat(aplicacion).hasFailed().getFailure()
                        .hasRootCauseMessage(ERROR_SECRETO));
    }

    @Test
    void fallaConMenosDeTreintaYDosBytesDecodificados() {
        contexto.withPropertyValues("SIMAP_JWT_SECRET=" + claveBase64(31))
                .run(aplicacion -> assertThat(aplicacion).hasFailed().getFailure()
                        .hasRootCauseMessage(ERROR_SECRETO));
    }

    @Test
    void aceptaTreintaYDosBytesYUsaQuinceMinutosPorDefecto() {
        comprobarVigencia(contexto.withPropertyValues("SIMAP_JWT_SECRET=" + SECRETO_PRUEBA), 900);
    }

    @ParameterizedTest
    @CsvSource({"1m, 60", "90s, 90", "15m, 900"})
    void aceptaLosLimitesYLlevaLaVigenciaConfiguradaAlToken(String vigencia, long segundos) {
        comprobarVigencia(contexto.withPropertyValues("SIMAP_JWT_SECRET=" + SECRETO_PRUEBA,
                "SIMAP_JWT_TTL=" + vigencia), segundos);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "59s", "901s", "0s", "-1m", "60001ms", "incorrecta"})
    void fallaConUnaVigenciaInvalidaOFueraDeLosLimites(String vigencia) {
        contexto.withPropertyValues("SIMAP_JWT_SECRET=" + SECRETO_PRUEBA, "SIMAP_JWT_TTL=" + vigencia)
                .run(aplicacion -> assertThat(aplicacion).hasFailed().getFailure()
                        .hasRootCauseMessage(ERROR_VIGENCIA));
    }

    private static void comprobarVigencia(ApplicationContextRunner configurado, long segundos) {
        configurado.run(aplicacion -> {
            assertThat(aplicacion).hasNotFailed().hasSingleBean(JwtDecoder.class);
            var configuracion = aplicacion.getBean(JwtConfiguracion.class);
            var reloj = Clock.fixed(AHORA, ZoneOffset.UTC);
            var emisor = configuracion.emisorTokenAcceso(aplicacion.getBean(JwtEncoder.class), reloj);

            var token = emisor.emitir(42, Set.of());
            var jwt = configuracion.decodificadorJwt(reloj).decode(token.valor());

            assertThat(jwt.getExpiresAt()).isEqualTo(AHORA.plusSeconds(segundos)).isEqualTo(token.expiraEn());
        });
    }

    private static String claveBase64(int longitud) {
        return Base64.getEncoder().encodeToString(new SecureRandom().generateSeed(longitud));
    }
}
