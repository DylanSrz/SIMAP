package com.simap.core.usuarios.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Locale;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ValidacionAdministradorSemillaTest {

    private static final String NOMBRE = "María Pérez";
    private static final String CORREO = "maria.perez+admin@example.org";
    private static final String CONTRASENA_FICTICIA = "Aa1!" + "a".repeat(8);

    @Test
    void aceptaDatosValidos() {
        assertDoesNotThrow(() -> ValidacionAdministradorSemilla.validar(NOMBRE, CORREO, "AdminSimap123!"));
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void normalizaElCorreoIndependientementeDeLaRegionDelSistema() {
        Locale original = Locale.getDefault();
        Locale visualizacion = Locale.getDefault(Locale.Category.DISPLAY);
        Locale formato = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            assertEquals("iris@example.org", NormalizacionCorreo.normalizar("IrIS@EXAMPLE.Org"));
            assertEquals("iris@example.org", NormalizacionCorreo.normalizar("iris@example.org"));
        } finally {
            Locale.setDefault(original);
            Locale.setDefault(Locale.Category.DISPLAY, visualizacion);
            Locale.setDefault(Locale.Category.FORMAT, formato);
        }
    }

    @ParameterizedTest(name = "[{index}]")
    @ValueSource(strings = {"\uD800", "\uDC00"})
    void rechazaUnSustitutoUtf16AisladoEnCadaCampo(String sustituto) {
        String mensaje = "Los datos del administrador semilla deben ser representables en UTF-8";

        var errorNombre = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE + sustituto, CORREO, CONTRASENA_FICTICIA));
        assertEquals(mensaje, errorNombre.getMessage());

        var errorCorreo = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE, sustituto + CORREO, CONTRASENA_FICTICIA));
        assertEquals(mensaje, errorCorreo.getMessage());

        var errorContrasena = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE, CORREO, CONTRASENA_FICTICIA + sustituto));
        assertEquals(mensaje, errorContrasena.getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\u00A0"})
    void requiereNombreCompleto(String nombre) {
        assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(nombre, CORREO, CONTRASENA_FICTICIA));
    }

    @Test
    void aplicaElLimiteDeNombreEnCaracteresUnicode() {
        // Esta letra ocupa dos unidades UTF-16 y permite detectar si se usa String.length() para el límite.
        String nombre = "𐐀".repeat(150);

        assertDoesNotThrow(() -> ValidacionAdministradorSemilla.validar(nombre, CORREO, CONTRASENA_FICTICIA));
        var error = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(nombre + "a", CORREO, CONTRASENA_FICTICIA));
        assertEquals("El nombre completo no puede superar 150 caracteres", error.getMessage());
    }

    @Test
    void rechazaElCaracterNuloEnElNombre() {
        assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar("María\0 Pérez", CORREO, CONTRASENA_FICTICIA));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\u00A0"})
    void requiereCorreo(String correo) {
        assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE, correo, CONTRASENA_FICTICIA));
    }

    @ParameterizedTest
    @ValueSource(strings = {"maria.example.org", "@example.org", "maria@", "maria@@example.org",
            "maria perez@example.org", " maria@example.org", "maria@example.org ", "maria@ex..org",
            "maria..perez@example.org", "maria@-example.org"})
    void rechazaCorreosConFormatoInvalido(String correo) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE, correo, CONTRASENA_FICTICIA));
        assertEquals("El correo del administrador semilla tiene un formato inválido", error.getMessage());
    }

    @Test
    void aceptaCorreoConDominioInterno() {
        assertDoesNotThrow(() -> ValidacionAdministradorSemilla.validar(
                NOMBRE, "maria@intranet", CONTRASENA_FICTICIA));
    }

    @Test
    void aplicaElLimiteDeCorreoEnCaracteres() {
        String correo = "é@" + "a".repeat(48) + "." + "b".repeat(48) + "." + "c".repeat(50);

        assertDoesNotThrow(() -> ValidacionAdministradorSemilla.validar(NOMBRE, correo, CONTRASENA_FICTICIA));
        var error = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE, "é" + correo, CONTRASENA_FICTICIA));
        assertEquals("El correo no puede superar 150 caracteres", error.getMessage());
    }

    // En los casos de contraseña, el índice permite identificar el caso sin mostrar sus argumentos en los reportes.
    @ParameterizedTest(name = "[{index}]")
    @NullAndEmptySource
    @ValueSource(strings = {"            ", "\t\n  ", "\u00A0"})
    void rechazaContrasenasAusentesOEnBlanco(String contrasena) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE, CORREO, contrasena));
        assertEquals("Se requiere la contraseña del administrador semilla", error.getMessage());
    }

    @ParameterizedTest(name = "[{index}]")
    @ValueSource(strings = {"abcdefghijkl1!", "ABCDEFGHIJKL1!", "Abcdefghijkl!",
            "Abcdefghijkl1", "Abcdefghijkl1 ", "Abcdefghijkl1\t"})
    void requiereLasCuatroCategoriasDeComposicion(String contrasena) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE, CORREO, contrasena));
        assertEquals("La contraseña debe incluir una mayúscula, una minúscula, un número y un carácter especial",
                error.getMessage());
        // Si se registra la excepción, su texto tampoco debe revelar la contraseña.
        assertFalse(error.toString().contains(contrasena));
    }

    @ParameterizedTest(name = "[{index}]")
    // El dígito arábigo-índico comprueba la categoría Unicode y el emoji distingue puntos de código de unidades UTF-16.
    @ValueSource(strings = {"Aa1!", "Áá١😀"})
    void cuentaDoceCaracteresAunqueUnoOcupeDosUnidadesUtf16(String inicio) {
        // Pasar de 11 a 12 aísla el mínimo de la política, con la composición ya satisfecha.
        String corta = inicio + "a".repeat(7);
        String enElMinimo = corta + "a";

        var error = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE, CORREO, corta));
        assertEquals("La contraseña debe tener al menos 12 caracteres", error.getMessage());
        assertFalse(error.toString().contains(corta));
        assertDoesNotThrow(() -> ValidacionAdministradorSemilla.validar(NOMBRE, CORREO, enElMinimo));
    }

    @ParameterizedTest(name = "[{index}]")
    @ValueSource(strings = {"a", "é", "😀"})
    void aceptaSetentaYDosBytesYRechazaSetentaYTres(String caracter) {
        // Con caracteres de 1, 2 y 4 bytes, distintas longitudes llegan al mismo límite de BCrypt.
        // Añadir un solo byte comprueba que se aceptan 72 y se rechazan 73.
        int repeticiones = 68 / caracter.getBytes(StandardCharsets.UTF_8).length;
        String enElMaximo = "Aa1!" + caracter.repeat(repeticiones);
        String demasiadoLarga = enElMaximo + " ";

        assertDoesNotThrow(() -> ValidacionAdministradorSemilla.validar(NOMBRE, CORREO, enElMaximo));
        var error = assertThrows(IllegalArgumentException.class,
                () -> ValidacionAdministradorSemilla.validar(NOMBRE, CORREO, demasiadoLarga));
        assertEquals("La contraseña no puede superar 72 bytes en UTF-8", error.getMessage());
        assertFalse(error.toString().contains(demasiadoLarga));
    }
}
