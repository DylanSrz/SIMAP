package com.simap.core.usuarios.infrastructure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class VerificadorContrasenaBCryptTest {

    private final GeneradorHashContrasenaBCrypt generadorSemilla = new GeneradorHashContrasenaBCrypt();
    private final VerificadorContrasenaBCrypt verificador = new VerificadorContrasenaBCrypt();

    @Test
    void verificaUnHashGeneradoPorElAdaptadorDeLaSemilla() {
        String contrasena = "PruebaDeHash1!";
        String hash = generadorSemilla.generar(contrasena);

        assertThat(verificador.verificar(contrasena, hash)).isTrue();
        assertThat(verificador.verificar("OtraPruebaDeHash2!", hash)).isFalse();
    }

    @Test
    void conservaEspaciosYCaracteresSinAplicarComplejidadNiNormalizacion() {
        String contrasena = " e\u0301\t ";
        String hash = generadorSemilla.generar(contrasena);

        assertThat(verificador.verificar(contrasena, hash)).isTrue();
        assertThat(verificador.verificar(contrasena.strip(), hash)).isFalse();
        assertThat(verificador.verificar(" é\t ", hash)).isFalse();
    }

    @ParameterizedTest
    @MethodSource("contrasenasEnElLimite")
    void verificaSetentaYDosBytesYRechazaElByteAdicional(String contrasena) {
        assertThat(contrasena.getBytes(StandardCharsets.UTF_8)).hasSize(72);
        String hash = generadorSemilla.generar(contrasena);

        assertThat(verificador.verificar(contrasena, hash)).isTrue();
        assertThat(verificador.verificar(contrasena + "x", hash)).isFalse();
    }

    static Stream<String> contrasenasEnElLimite() {
        return Stream.of("a".repeat(72), "Aa1!" + "é".repeat(32) + "😀");
    }

    @ParameterizedTest
    @NullAndEmptySource
    void rechazaUnaEntradaAusenteOVacia(String contrasena) {
        String hashDeEntradaVacia = new BCryptPasswordEncoder(4).encode("");
        assertThat(verificador.verificar(contrasena, hashDeEntradaVacia)).isFalse();
    }

    @Test
    void rechazaUnSustitutoUtf16AisladoAunqueLaSustitucionCoincidaConLaCredencial() {
        String hash = generadorSemilla.generar("a?b");

        assertThat(verificador.verificar("a" + (char) 0xd800 + "b", hash)).isFalse();
        assertThat(verificador.verificar("a?b", hash)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "hash-malformado"})
    void rechazaHashesAusentesOMalformados(String hash) {
        assertThat(verificador.verificar("entrada-ficticia", hash)).isFalse();
    }

    @Test
    void rechazaUnaVersionIncompatibleYUnCosteFueraDelRango() {
        String hash = VerificadorContrasenaBCrypt.HASH_FICTICIO;

        assertThat(verificador.verificar("entrada-ficticia", hash.replace("$2a$", "$2x$"))).isFalse();
        assertThat(verificador.verificar("entrada-ficticia", hash.replace("$12$", "$03$"))).isFalse();
        String hashCostoso = new BCryptPasswordEncoder(13).encode("prueba de coste");
        assertThat(verificador.verificar("prueba de coste", hashCostoso)).isFalse();
    }

    @Test
    void rechazaIncondicionalmenteLaCredencialFicticiaAunqueCoincida() {
        String hash = VerificadorContrasenaBCrypt.HASH_FICTICIO;
        assertThat(hash).startsWith("$2a$12$");
        assertThat(new BCryptPasswordEncoder().matches("entrada-ficticia", hash)).isTrue();

        assertThat(verificador.verificar("entrada-ficticia", null)).isFalse();
        assertThat(verificador.verificar("entrada-ficticia", hash)).isFalse();
    }
}
