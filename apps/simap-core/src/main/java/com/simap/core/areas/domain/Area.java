package com.simap.core.areas.domain;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Ubicación de la planta que agrupa motores y conserva su identidad al cambiar de nombre.
 */
public final class Area {

    private static final int LONGITUD_MAX_NOMBRE = 120;
    private static final int LONGITUD_MAX_CODIGO = 30;
    // Elimina los espacios al inicio y al final del texto, incluidos los espacios
    // especiales de Unicode que pueden aparecer al copiar contenido de otros documentos.
    private static final Pattern ESPACIOS_EXTERIORES =
            Pattern.compile("\\A\\s+|(?<!\\s)\\s+\\z", Pattern.UNICODE_CHARACTER_CLASS);

    private final Long id;
    private final String codigo;
    private String nombre;
    private final String descripcion;
    private final Long areaPadreId;
    private boolean activa;

    private Area(Long id, String codigo, String nombre, String descripcion, Long areaPadreId, boolean activa) {
        if (areaPadreId != null && areaPadreId <= 0) {
            throw new IllegalArgumentException("El identificador del área padre debe ser positivo");
        }
        if (areaPadreId != null && areaPadreId.equals(id)) {
            throw new IllegalArgumentException("Un área no puede ser su propia área padre");
        }
        this.id = id;
        this.codigo = normalizarCodigo(codigo);
        this.nombre = normalizarNombre(nombre);
        if (descripcion != null) {
            validarTexto(descripcion, "La descripción del área");
        }
        this.descripcion = descripcion;
        this.areaPadreId = areaPadreId;
        this.activa = activa;
    }

    /**
     * Crea un área activa cuyo identificador se asignará al almacenarla.
     * La descripción y el área padre son opcionales.
     */
    public static Area crear(String codigo, String nombre, String descripcion, Long areaPadreId) {
        return new Area(null, codigo, nombre, descripcion, areaPadreId, true);
    }

    /**
     * Reconstruye un área registrada con el identificador y estado obtenidos al consultarla.
     * Aplica las mismas reglas de normalización que la creación.
     */
    public static Area reconstruir(long id, String codigo, String nombre, String descripcion,
            Long areaPadreId, boolean activa) {
        if (id <= 0) {
            throw new IllegalArgumentException("El identificador del área debe ser positivo");
        }
        return new Area(id, codigo, nombre, descripcion, areaPadreId, activa);
    }

    /**
     * Cambia el nombre visible y conserva el identificador y el código.
     * La unicidad del nombre entre áreas se verifica fuera de esta entidad.
     */
    public void renombrar(String nuevoNombre) {
        this.nombre = normalizarNombre(nuevoNombre);
    }

    /**
     * Desactiva el área si el recuento de motores activos es cero. Si ya está inactiva, conserva ese estado.
     * Rechaza recuentos negativos e informa la cantidad en la excepción si hay motores activos.
     * La aplicación debe obtener el recuento y coordinar la consulta con la persistencia del cambio.
     */
    public void desactivar(long cantidadMotoresActivos) {
        if (cantidadMotoresActivos < 0) {
            throw new IllegalArgumentException("La cantidad de motores activos no puede ser negativa");
        }
        if (cantidadMotoresActivos > 0) {
            throw new AreaConMotoresActivosException(cantidadMotoresActivos);
        }
        this.activa = false;
    }

    public Long id() {
        return id;
    }

    public String codigo() {
        return codigo;
    }

    public String nombre() {
        return nombre;
    }

    public String descripcion() {
        return descripcion;
    }

    public Long areaPadreId() {
        return areaPadreId;
    }

    public boolean activa() {
        return activa;
    }

    private static String normalizarNombre(String nombre) {
        String nombreNormalizado = nombre == null ? "" : quitarEspaciosExteriores(nombre);
        if (nombreNormalizado.isEmpty()) {
            throw new IllegalArgumentException("Se requiere el nombre del área");
        }
        // PostgreSQL cuenta caracteres, incluso si Java los representa con dos unidades UTF-16.
        if (nombreNormalizado.codePointCount(0, nombreNormalizado.length()) > LONGITUD_MAX_NOMBRE) {
            throw new IllegalArgumentException("El nombre del área no puede superar " + LONGITUD_MAX_NOMBRE + " caracteres");
        }
        validarTexto(nombreNormalizado, "El nombre del área");
        return nombreNormalizado;
    }

    private static String normalizarCodigo(String codigo) {
        String codigoNormalizado = codigo == null ? "" : quitarEspaciosExteriores(codigo);
        if (codigoNormalizado.isEmpty()) {
            throw new IllegalArgumentException("Se requiere el código del área");
        }
        if (codigoNormalizado.codePointCount(0, codigoNormalizado.length()) > LONGITUD_MAX_CODIGO) {
            throw new IllegalArgumentException("El código del área no puede superar " + LONGITUD_MAX_CODIGO + " caracteres");
        }
        validarTexto(codigoNormalizado, "El código del área");
        return codigoNormalizado;
    }

    private static void validarTexto(String texto, String campo) {
        if (texto.indexOf('\0') >= 0) {
            throw new IllegalArgumentException(campo + " no puede contener el carácter nulo (U+0000)");
        }
        // El codificador detecta sustitutos UTF-16 aislados antes de que se reemplacen al convertir a UTF-8.
        if (!StandardCharsets.UTF_8.newEncoder().canEncode(texto)) {
            throw new IllegalArgumentException(campo + " debe ser representable en UTF-8");
        }
    }

    private static String quitarEspaciosExteriores(String texto) {
        return ESPACIOS_EXTERIORES.matcher(texto).replaceAll("");
    }
}
