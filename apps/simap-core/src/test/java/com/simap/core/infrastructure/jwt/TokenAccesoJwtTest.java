package com.simap.core.infrastructure.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.Base64URL;
import com.nimbusds.jwt.JWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncodingException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenAccesoJwtTest {

    private static final Instant EMISION = Instant.parse("2026-12-31T15:00:00Z");
    private static final Instant EXPIRACION = EMISION.plusSeconds(900);
    private static final Instant AHORA = EMISION.plusMillis(321);
    private static final byte[] CLAVE = new SecureRandom().generateSeed(64);

    @Test
    void firmaYVerificaLosClaimsConLaMismaExpiracionQueElPuerto() {
        var configuracion = configuracion(CLAVE, "15m");
        var emisor = configuracion.emisorTokenAcceso(configuracion.codificadorJwt(), reloj(AHORA));
        var token = emisor.emitir(42, Set.of("MAQUINA_VER", "ANOMALIA_REPORTAR"));

        var jwt = configuracion.decodificadorJwt(reloj(AHORA)).decode(token.valor());

        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
        assertThat(jwt.getClaims()).containsOnlyKeys("sub", "iss", "aud", "iat", "exp", "permisos");
        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaims()).containsEntry("iss", "simap-core");
        assertThat(jwt.getAudience()).containsExactly("simap-api");
        assertThat(jwt.getIssuedAt()).isEqualTo(EMISION);
        assertThat(jwt.getExpiresAt()).isEqualTo(EXPIRACION).isEqualTo(token.expiraEn());
        assertThat(jwt.getClaimAsStringList("permisos")).containsExactlyInAnyOrder("MAQUINA_VER", "ANOMALIA_REPORTAR");
    }

    @Test
    void conservaUnaColeccionVaciaDePermisos() {
        var configuracion = configuracion(CLAVE, "15m");
        var emisor = configuracion.emisorTokenAcceso(configuracion.codificadorJwt(), reloj(AHORA));

        assertThat(decodificador(AHORA).decode(emisor.emitir(42, Set.of()).valor())
                .getClaimAsStringList("permisos")).isEmpty();
    }

    @Test
    void propagaUnFalloOperativoDeFirmaSinElDiagnosticoDelCodificador() {
        var configuracion = configuracion(CLAVE, "15m");
        var emisor = configuracion.emisorTokenAcceso(parametros -> {
            throw new JwtEncodingException("detalle interno de prueba");
        }, reloj(AHORA));

        assertThatThrownBy(() -> emisor.emitir(42, Set.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo emitir el token de acceso")
                .hasNoCause();
    }

    @Test
    void rechazaUnaFirmaManipulada() throws Exception {
        String token = firmado(claimsValidos(), JWSAlgorithm.HS256);
        String[] partes = token.split("\\.");
        byte[] firma = new Base64URL(partes[2]).decode();
        firma[0] ^= 1;

        comprobarRechazo(decodificador(AHORA), partes[0] + "." + partes[1] + "." + Base64URL.encode(firma));
    }

    @Test
    void rechazaUnaClaveIncorrecta() throws Exception {
        var decodificador = configuracion(new SecureRandom().generateSeed(64), "15m").decodificadorJwt(reloj(AHORA));

        comprobarRechazo(decodificador, firmado(claimsValidos(), JWSAlgorithm.HS256));
    }

    @Test
    void rechazaOtroAlgoritmoAunqueLaFirmaUseLaMismaClave() throws Exception {
        comprobarRechazo(decodificador(AHORA), firmado(claimsValidos(), JWSAlgorithm.HS384));
    }

    @Test
    void rechazaElTokenSinFirma() throws Exception {
        var token = new PlainJWT(JWTClaimsSet.parse(claimsValidos()));

        comprobarRechazo(decodificador(AHORA), token.serialize());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "token-malformado"})
    void rechazaUnaEntradaAusenteOMalformada(String token) {
        comprobarRechazo(decodificador(AHORA), token);
    }

    @Test
    void sanitizaUnRechazoSinPropagarElDiagnosticoNiLaCausa() {
        JwtDecoder decodificador = token -> {
            throw new BadJwtException("detalle ficticio del token",
                    new IllegalArgumentException("causa ficticia del rechazo"));
        };

        assertThatThrownBy(() -> JwtConfiguracion.decodificarSinDetalles(decodificador, "token-de-prueba"))
                .isExactlyInstanceOf(BadJwtException.class)
                .hasMessage("Token de acceso inválido")
                .hasNoCause();
    }

    @Test
    void sanitizaUnFalloJoseDeNimbusYConservaSuTipoOperativo() throws Exception {
        var procesador = new DefaultJWTProcessor<SecurityContext>() {
            @Override
            public JWTClaimsSet process(JWT jwt, SecurityContext contexto) throws JOSEException {
                throw new JOSEException("detalle ficticio del proveedor",
                        new IllegalStateException("causa ficticia del fallo"));
            }
        };
        var decodificador = new NimbusJwtDecoder(procesador);
        String token = firmado(claimsValidos(), JWSAlgorithm.HS256);

        assertThatThrownBy(() -> JwtConfiguracion.decodificarSinDetalles(decodificador, token))
                .isExactlyInstanceOf(JwtException.class)
                .hasMessage("No se pudo validar el token de acceso")
                .hasNoCause();
    }

    @Test
    void aceptaHastaJustoAntesDeExpirarYRechazaAlVencer() throws Exception {
        String token = firmado(claimsValidos(), JWSAlgorithm.HS256);

        assertThat(decodificador(EXPIRACION.minusNanos(1)).decode(token).getExpiresAt()).isEqualTo(EXPIRACION);
        comprobarRechazo(decodificador(EXPIRACION), token);
        comprobarRechazo(decodificador(EXPIRACION.plusSeconds(1)), token);
    }

    @Test
    void respetaNotBeforeYLoAceptaEnElInstanteExacto() throws Exception {
        Instant noAntesDe = EMISION.plusSeconds(30);
        var claims = claimsValidos();
        claims.put("nbf", noAntesDe.getEpochSecond());
        String token = firmado(claims, JWSAlgorithm.HS256);

        comprobarRechazo(decodificador(noAntesDe.minusNanos(1)), token);
        assertThat(decodificador(noAntesDe).decode(token).getNotBefore()).isEqualTo(noAntesDe);
    }

    @Test
    void rechazaUnaDuracionSuperiorALaConfiguradaAunqueSeaMenorQueQuinceMinutos() throws Exception {
        var claims = claimsValidos();
        claims.put("exp", EMISION.plusSeconds(61).getEpochSecond());
        var decodificador = configuracion(CLAVE, "1m").decodificadorJwt(reloj(AHORA));

        comprobarRechazo(decodificador, firmado(claims, JWSAlgorithm.HS256));
    }

    @ParameterizedTest
    @ValueSource(strings = {"sub", "iss", "aud", "iat", "exp", "permisos"})
    void rechazaUnClaimObligatorioAusente(String nombre) throws Exception {
        var claims = claimsValidos();
        claims.remove(nombre);

        comprobarRechazo(decodificador(AHORA), firmado(claims, JWSAlgorithm.HS256));
    }

    @ParameterizedTest
    @MethodSource("claimsInvalidos")
    void rechazaClaimsInvalidosAunqueTenganFirmaCorrecta(String nombre, Object valor) throws Exception {
        var claims = claimsValidos();
        claims.put(nombre, valor);

        comprobarRechazo(decodificador(AHORA), firmado(claims, JWSAlgorithm.HS256));
    }

    static Stream<Arguments> claimsInvalidos() {
        return Stream.of(
                Arguments.of("sub", ""),
                Arguments.of("sub", "0"),
                Arguments.of("sub", "-1"),
                Arguments.of("sub", "+42"),
                Arguments.of("sub", "9223372036854775808"),
                Arguments.of("sub", 42),
                Arguments.of("iss", "otro-emisor"),
                Arguments.of("aud", List.of("otra-api")),
                Arguments.of("aud", List.of("simap-api", "otra-api")),
                Arguments.of("aud", 42),
                Arguments.of("permisos", "MAQUINA_VER"),
                Arguments.of("permisos", List.of("MAQUINA_VER", 42)),
                Arguments.of("permisos", List.of(" ")),
                Arguments.of("permisos", null),
                Arguments.of("iat", Long.toString(EMISION.getEpochSecond())),
                Arguments.of("iat", EMISION.plusSeconds(1).getEpochSecond()),
                Arguments.of("iat", EMISION.getEpochSecond() + 0.75),
                Arguments.of("exp", EXPIRACION.getEpochSecond() + 0.75),
                Arguments.of("exp", EMISION.getEpochSecond()),
                Arguments.of("exp", EMISION.minusSeconds(1).getEpochSecond()),
                Arguments.of("exp", EXPIRACION.plusSeconds(1).getEpochSecond()),
                Arguments.of("nbf", EXPIRACION.getEpochSecond()),
                Arguments.of("nbf", EMISION.getEpochSecond() + 0.75),
                Arguments.of("nbf", "mañana"),
                Arguments.of("nbf", null));
    }

    private static Map<String, Object> claimsValidos() {
        return new HashMap<>(Map.of(
                "sub", "42", "iss", "simap-core", "aud", List.of("simap-api"),
                "iat", EMISION.getEpochSecond(), "exp", EXPIRACION.getEpochSecond(),
                "permisos", List.of("MAQUINA_VER")));
    }

    private static String firmado(Map<String, Object> claims, JWSAlgorithm algoritmo) throws JOSEException {
        var jws = new JWSObject(new JWSHeader(algoritmo), new Payload(claims));
        jws.sign(new MACSigner(CLAVE));
        return jws.serialize();
    }

    private static JwtConfiguracion configuracion(byte[] clave, String vigencia) {
        var entorno = new MockEnvironment()
                .withProperty("simap.autenticacion.jwt.secreto", Base64.getEncoder().encodeToString(clave))
                .withProperty("simap.autenticacion.jwt.vigencia", vigencia);
        return new JwtConfiguracion(entorno);
    }

    private static JwtDecoder decodificador(Instant ahora) {
        return configuracion(CLAVE, "15m").decodificadorJwt(reloj(ahora));
    }

    private static Clock reloj(Instant ahora) {
        return Clock.fixed(ahora, ZoneOffset.UTC);
    }

    private static void comprobarRechazo(JwtDecoder decodificador, String token) {
        assertThatThrownBy(() -> decodificador.decode(token))
                .isInstanceOf(BadJwtException.class)
                .hasMessage("Token de acceso inválido")
                .hasNoCause();
    }
}
