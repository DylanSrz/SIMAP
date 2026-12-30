package com.simap.core.usuarios.domain;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

public final class ValidacionAdministradorSemilla {

    private static final int MAXIMO_CARACTERES_NOMBRE_Y_CORREO = 150;
    private static final int MINIMO_CARACTERES_CONTRASENA = 12;
    private static final int MAXIMO_BYTES_CONTRASENA = 72;
    private static final Pattern ESPACIOS = Pattern.compile("\\s*", Pattern.UNICODE_CHARACTER_CLASS);
    // En Unicode, P agrupa la puntuación y S los símbolos, incluidos muchos emojis.
    private static final Pattern CARACTER_ESPECIAL = Pattern.compile("[\\p{P}\\p{S}]");

    // Admite direcciones simples, incluidos dominios internos sin punto.
    // Antes de @, cada segmento admite letras, marcas, números y signos como + o _.
    private static final String SEGMENTO_LOCAL = "[\\p{L}\\p{M}\\p{N}!#$%&'*+/=?^_`{|}~\\-]+";
    // En el dominio, los guiones solo pueden ir dentro de una etiqueta.
    private static final String ETIQUETA_DOMINIO = "[\\p{L}\\p{N}](?:[\\p{L}\\p{M}\\p{N}-]*[\\p{L}\\p{M}\\p{N}])?";
    // Los puntos separan segmentos o etiquetas y nunca dejan uno vacío.
    private static final Pattern CORREO = Pattern.compile(
            SEGMENTO_LOCAL + "(?:\\." + SEGMENTO_LOCAL + ")*@" + ETIQUETA_DOMINIO + "(?:\\." + ETIQUETA_DOMINIO + ")*");

    private ValidacionAdministradorSemilla() {}

    public static void validar(String nombreCompleto, String correo, String contrasena) {
        validarNombre(nombreCompleto);
        validarCorreo(correo);
        validarContrasena(contrasena);
    }

    private static void validarNombre(String nombreCompleto) {
        if (nombreCompleto == null || ESPACIOS.matcher(nombreCompleto).matches()) {
            throw new IllegalArgumentException("Se requiere el nombre completo del administrador semilla");
        }
        if (nombreCompleto.codePointCount(0, nombreCompleto.length()) > MAXIMO_CARACTERES_NOMBRE_Y_CORREO) {
            throw new IllegalArgumentException("El nombre completo no puede superar 150 caracteres");
        }
        validarUtf8(nombreCompleto);
        // PostgreSQL no admite el carácter nulo en valores de texto.
        if (nombreCompleto.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("El nombre completo no puede contener el carácter nulo");
        }
    }

    private static void validarCorreo(String correo) {
        if (correo == null || ESPACIOS.matcher(correo).matches()) {
            throw new IllegalArgumentException("Se requiere el correo del administrador semilla");
        }
        if (correo.codePointCount(0, correo.length()) > MAXIMO_CARACTERES_NOMBRE_Y_CORREO) {
            throw new IllegalArgumentException("El correo no puede superar 150 caracteres");
        }
        validarUtf8(correo);
        if (!CORREO.matcher(correo).matches()) {
            throw new IllegalArgumentException("El correo del administrador semilla tiene un formato inválido");
        }
    }

    private static void validarContrasena(String contrasena) {
        if (contrasena == null || ESPACIOS.matcher(contrasena).matches()) {
            throw new IllegalArgumentException("Se requiere la contraseña del administrador semilla");
        }
        // El mínimo cuenta puntos de código. Un emoji como 😀 cuenta como uno aunque ocupe cuatro bytes en UTF-8.
        if (contrasena.codePointCount(0, contrasena.length()) < MINIMO_CARACTERES_CONTRASENA) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 12 caracteres");
        }
        validarUtf8(contrasena);
        // BCrypt limita los bytes de entrada; se valida el valor tal como se recibió.
        if (contrasena.length() > MAXIMO_BYTES_CONTRASENA
                || contrasena.getBytes(StandardCharsets.UTF_8).length > MAXIMO_BYTES_CONTRASENA) {
            throw new IllegalArgumentException("La contraseña no puede superar 72 bytes en UTF-8");
        }
        if (contrasena.codePoints().noneMatch(Character::isUpperCase)
                || contrasena.codePoints().noneMatch(Character::isLowerCase)
                || contrasena.codePoints().noneMatch(Character::isDigit)
                || !CARACTER_ESPECIAL.matcher(contrasena).find()) {
            throw new IllegalArgumentException(
                    "La contraseña debe incluir una mayúscula, una minúscula, un número y un carácter especial");
        }
    }

    private static void validarUtf8(String valor) {
        // La conversión a UTF-8 puede sustituir en silencio los pares UTF-16 incompletos.
        if (!StandardCharsets.UTF_8.newEncoder().canEncode(valor)) {
            throw new IllegalArgumentException("Los datos del administrador semilla deben ser representables en UTF-8");
        }
    }
}
