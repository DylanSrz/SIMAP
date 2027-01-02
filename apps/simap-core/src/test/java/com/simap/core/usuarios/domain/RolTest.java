package com.simap.core.usuarios.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RolTest {

    private static final Set<String> PERMISOS = Set.of("MAQUINA_VER");

    @Test
    void creaUnRolActivoConNombreNormalizadoYPermisosInmutables() {
        var permisos = new HashSet<>(PERMISOS);

        Rol rol = Rol.crear(" \u00A0Técnico\t  de\n planta\u202F", "", permisos);
        permisos.clear();

        assertNull(rol.id());
        assertEquals("Técnico de planta", rol.nombre());
        assertEquals("", rol.descripcion());
        assertEquals(PERMISOS, rol.permisos());
        assertThrows(UnsupportedOperationException.class, () -> rol.permisos().clear());
        assertTrue(rol.activo());
        assertFalse(rol.esSistema());
        assertFalse(rol.esPlantilla());
    }

    @Test
    void laClaveComparaEspaciosYMayusculasSinDependerDeLaRegion() {
        assertEquals(Rol.claveNombre("TÉCNICO  DE PLANTA"), Rol.claveNombre("\u00A0técnico de planta"));
        assertEquals(Rol.claveNombre("ΟΣ"), Rol.claveNombre("οσ"));
        assertEquals(Rol.claveNombre("ΟΣ"), Rol.claveNombre("ος"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"\t \u00A0", "Rol\0inválido", "Rol\uD800inválido"})
    void rechazaNombresInvalidos(String nombre) {
        assertThrows(IllegalArgumentException.class, () -> Rol.crear(nombre, "", PERMISOS));
    }

    @Test
    void mideElNombreNormalizadoEnCaracteresDePostgresql() {
        String nombre = "\uD83D\uDEE0".repeat(60);

        assertEquals(nombre, Rol.crear(" " + nombre + "\t", "", PERMISOS).nombre());
        assertThrows(IllegalArgumentException.class, () -> Rol.crear(nombre + "a", "", PERMISOS));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Descripción\0inválida", "Descripción\uD800inválida"})
    void rechazaDescripcionesIncompatiblesConPostgresql(String descripcion) {
        assertThrows(IllegalArgumentException.class, () -> Rol.crear("Técnico", descripcion, PERMISOS));
    }

    @Test
    void exigeUnaDescripcionNoNula() {
        assertThrows(IllegalArgumentException.class, () -> Rol.crear("Técnico", null, PERMISOS));
    }

    @Test
    void rechazaUnConjuntoAusenteVacioOConCodigosInvalidos() {
        var permisosConNulo = new HashSet<>(PERMISOS);
        permisosConNulo.add(null);

        assertThrows(IllegalArgumentException.class, () -> Rol.crear("Técnico", "", null));
        assertThrows(IllegalArgumentException.class, () -> Rol.crear("Técnico", "", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> Rol.crear("Técnico", "", Set.of(" ")));
        assertThrows(IllegalArgumentException.class, () -> Rol.crear("Técnico", "", permisosConNulo));
    }

    @Test
    void editaUnaPlantillaYConservaSuIdentidad() {
        Rol plantilla = new Rol(4L, "OPERADOR", "", false, true, true, PERMISOS);

        Rol editado = plantilla.editar("Operador de planta", "Turno nocturno", false, Set.of("ANOMALIA_REPORTAR"));

        assertEquals(new Rol(4L, "Operador de planta", "Turno nocturno", false, true, false,
                Set.of("ANOMALIA_REPORTAR")), editado);
        assertTrue(plantilla.activo());
        assertEquals(PERMISOS, plantilla.permisos());
    }

    @Test
    void protegeLosRolesDeSistema() {
        Rol administrador = new Rol(1L, "ADMINISTRADOR", "", true, false, true, Set.of(Permiso.ROL_GESTIONAR));

        assertThrows(RolDeSistemaException.class, administrador::validarModificable);
        assertThrows(RolDeSistemaException.class, () -> administrador.editar("Otro", "", true, PERMISOS));
    }
}
