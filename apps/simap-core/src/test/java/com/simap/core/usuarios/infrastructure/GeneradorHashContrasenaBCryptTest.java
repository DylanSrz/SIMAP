package com.simap.core.usuarios.infrastructure;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeneradorHashContrasenaBCryptTest {

    private static final String CONTRASENA_FICTICIA = "PruebaDeHash1!";

    private final GeneradorHashContrasenaBCrypt generador = new GeneradorHashContrasenaBCrypt();
    private final BCryptPasswordEncoder verificador = new BCryptPasswordEncoder();

    @Test
    void generaUnHashVerificableConCosteDoce() {
        String hash = generador.generar(CONTRASENA_FICTICIA);

        assertThat(hash).isNotEqualTo(CONTRASENA_FICTICIA);
        assertThat(hash.split("\\$")[2]).isEqualTo("12");
        assertThat(verificador.matches(CONTRASENA_FICTICIA, hash)).isTrue();
        assertThat(verificador.matches("OtraPruebaDeHash2!", hash)).isFalse();
    }

    @Test
    void usaUnaSalDistintaAunqueSeRepitaLaContrasena() {
        String primerHash = generador.generar(CONTRASENA_FICTICIA);
        String segundoHash = generador.generar(CONTRASENA_FICTICIA);

        assertThat(primerHash).isNotEqualTo(segundoHash);
        assertThat(verificador.matches(CONTRASENA_FICTICIA, primerHash)).isTrue();
        assertThat(verificador.matches(CONTRASENA_FICTICIA, segundoHash)).isTrue();
    }

    @Test
    void verificaUnicodeEnElLimiteDeSetentaYDosBytes() {
        String contrasena = "Aa1!" + "é".repeat(32) + "😀";

        assertThat(contrasena.getBytes(StandardCharsets.UTF_8)).hasSize(72);
        assertThat(verificador.matches(contrasena, generador.generar(contrasena))).isTrue();
    }

    @Test
    void rechazaElByteAdicionalSinExponerLaContrasena() {
        // Con 73 bytes y menos de 72 caracteres, el caso detecta truncamiento y confusión de unidades.
        String contrasena = "Aa1!" + "é".repeat(32) + "😀x";
        assertThat(contrasena.getBytes(StandardCharsets.UTF_8)).hasSize(73);

        assertThatThrownBy(() -> generador.generar(contrasena))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo generar el hash de la contraseña")
                .hasMessageNotContaining(contrasena)
                .hasNoCause();
    }
}
