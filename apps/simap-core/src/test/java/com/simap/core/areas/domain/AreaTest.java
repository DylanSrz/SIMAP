package com.simap.core.areas.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AreaTest {

    @Test
    void creaUnAreaActivaSinIdentificadorPersistido() {
        Area area = Area.crear("BOD-01", "Bodega", "  Acceso por el patio\n", 8L);

        assertNull(area.id());
        assertEquals("BOD-01", area.codigo());
        assertEquals("Bodega", area.nombre());
        assertEquals("  Acceso por el patio\n", area.descripcion());
        assertEquals(8L, area.areaPadreId());
        assertTrue(area.activa());
    }

    @Test
    void permiteCrearUnAreaSinDescripcionNiPadre() {
        Area area = Area.crear("PLANTA-01", "Planta", null, null);

        assertNull(area.descripcion());
        assertNull(area.areaPadreId());
    }

    @Test
    void quitaEspaciosExterioresDelNombreYConservaSuEscritura() {
        Area area = Area.crear("BOD-01", "\t\u00A0Bodega  de Motores\u00A0 ", null, null);

        assertEquals("Bodega  de Motores", area.nombre());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\0", "\uD800", "\uDC00"})
    void rechazaTextoIncompatibleEnCadaCampoAlCrear(String caracter) {
        assertThrows(IllegalArgumentException.class,
                () -> Area.crear("BOD-01", "Bodega" + caracter, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> Area.crear("BOD-01" + caracter, "Bodega", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> Area.crear("BOD-01", "Bodega", "Patio" + caracter, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\0", "\uD800", "\uDC00"})
    void rechazaTextoIncompatibleEnCadaCampoAlReconstruir(String caracter) {
        assertThrows(IllegalArgumentException.class,
                () -> Area.reconstruir(42L, "BOD-01", "Bodega" + caracter, null, null, true));
        assertThrows(IllegalArgumentException.class,
                () -> Area.reconstruir(42L, "BOD-01" + caracter, "Bodega", null, null, true));
        assertThrows(IllegalArgumentException.class,
                () -> Area.reconstruir(42L, "BOD-01", "Bodega", "Patio" + caracter, null, true));
    }

    @Test
    void conservaUnicodeSuplementarioYLaDescripcionSinRecortar() {
        String descripcion = " \u00A0Acceso por el patio 🛠\n";
        Area creada = Area.crear(" 𐐀-01 ", " Almacén 🛠 ", descripcion, null);
        Area reconstruida = Area.reconstruir(42L, creada.codigo(), creada.nombre(), creada.descripcion(), null, true);

        assertEquals("𐐀-01", creada.codigo());
        assertEquals("Almacén 🛠", creada.nombre());
        assertEquals(descripcion, creada.descripcion());
        assertEquals(descripcion, reconstruida.descripcion());

        reconstruida.renombrar(" Patio 🚪 ");

        assertEquals("Patio 🚪", reconstruida.nombre());
        assertEquals(descripcion, reconstruida.descripcion());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n", "\u00A0"})
    void rechazaNombresAusentesOEnBlanco(String nombre) {
        assertThrows(IllegalArgumentException.class, () -> Area.crear("BOD-01", nombre, null, null));
    }

    @Test
    void aplicaElLimiteDeNombreEnCaracteresTrasQuitarLosEspaciosExteriores() {
        // Esta letra ocupa dos unidades UTF-16 y cuenta como un carácter en PostgreSQL.
        String nombre = "𐐀".repeat(120);

        assertEquals(nombre, Area.crear("BOD-01", " " + nombre + " ", null, null).nombre());
        assertThrows(IllegalArgumentException.class, () -> Area.crear("BOD-01", nombre + "a", null, null));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n", "\u00A0"})
    void rechazaCodigosAusentesOEnBlanco(String codigo) {
        assertThrows(IllegalArgumentException.class, () -> Area.crear(codigo, "Bodega", null, null));
    }

    @Test
    void quitaEspaciosExterioresDelCodigoYConservaSuEscrituraAlCrear() {
        Area area = Area.crear("\t\u00A0Bod  A\u00A0 ", "Bodega", null, null);

        assertEquals("Bod  A", area.codigo());
    }

    @Test
    void aplicaElLimiteDeCodigoEnCaracteresTrasQuitarLosEspaciosExteriores() {
        String codigo = "𐐀".repeat(30);

        assertEquals(codigo, Area.crear(" " + codigo + "\u00A0", "Bodega", null, null).codigo());
        assertThrows(IllegalArgumentException.class,
                () -> Area.crear(" " + codigo + "1\u00A0", "Bodega", null, null));
    }

    @Test
    void normalizaElCodigoAlReconstruir() {
        Area area = Area.reconstruir(42L, " \u00A0Bod  A\t", "Bodega", null, null, true);

        assertEquals("Bod  A", area.codigo());
    }

    @Test
    void reconstruyeUnAreaInactivaConSuIdentificadorPersistido() {
        Area area = Area.reconstruir(42L, "BOD-01", "Bodega", null, null, false);

        assertEquals(42L, area.id());
        assertFalse(area.activa());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void rechazaIdentificadoresPersistidosQueNoSeanPositivos(long id) {
        assertThrows(IllegalArgumentException.class, () -> Area.reconstruir(id, "BOD-01", "Bodega", null, null, true));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void rechazaIdentificadoresDelPadreQueNoSeanPositivos(long areaPadreId) {
        assertThrows(IllegalArgumentException.class, () -> Area.crear("BOD-01", "Bodega", null, areaPadreId));
    }

    @Test
    void rechazaUnAreaQueSeReferenciaComoSuPropioPadre() {
        assertThrows(IllegalArgumentException.class,
                () -> Area.reconstruir(42L, "BOD-01", "Bodega", null, 42L, true));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void renombraUnAreaConservandoSuIdentidadYElRestoDeSusDatos(boolean activa) {
        Area area = Area.reconstruir(42L, " Bod  A ", "Bodega", "Acceso por el patio", 8L, activa);

        area.renombrar("  Almacén Central  ");

        assertEquals("Almacén Central", area.nombre());
        assertEquals(42L, area.id());
        assertEquals("Bod  A", area.codigo());
        assertEquals("Acceso por el patio", area.descripcion());
        assertEquals(8L, area.areaPadreId());
        assertEquals(activa, area.activa());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void conservaElNombreSiElRenombradoEstaEnBlanco(String nuevoNombre) {
        Area area = Area.crear("BOD-01", "Bodega", null, null);

        assertThrows(IllegalArgumentException.class, () -> area.renombrar(nuevoNombre));
        assertEquals("Bodega", area.nombre());
    }

    @Test
    void conservaElNombreSiElRenombradoSuperaElLimite() {
        Area area = Area.crear("BOD-01", "Bodega", null, null);

        assertThrows(IllegalArgumentException.class, () -> area.renombrar("a".repeat(121)));
        assertEquals("Bodega", area.nombre());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\0", "\uD800", "\uDC00"})
    void conservaElNombreYElEstadoSiElRenombradoContieneTextoIncompatible(String caracter) {
        Area area = Area.reconstruir(42L, "BOD-01", "Bodega", null, null, false);

        assertThrows(IllegalArgumentException.class, () -> area.renombrar("Almacén" + caracter));

        assertEquals("Bodega", area.nombre());
        assertFalse(area.activa());
    }

    @Test
    void desactivaElAreaSinMotoresActivosYConservaSuIdentidad() {
        Area area = Area.reconstruir(42L, "BOD-01", "Bodega", null, null, true);
        assertTrue(area.activa());

        area.desactivar(0);
        area.desactivar(0);

        assertFalse(area.activa());
        assertEquals(42L, area.id());
        assertEquals("BOD-01", area.codigo());
    }

    @ParameterizedTest
    @ValueSource(longs = {3L, 3_000_000_000L})
    void impideDesactivarElAreaEIndicaLaCantidadDeMotoresActivos(long cantidadMotoresActivos) {
        Area area = Area.crear("BOD-01", "Bodega", null, null);

        var error = assertThrows(AreaConMotoresActivosException.class, () -> area.desactivar(cantidadMotoresActivos));

        assertEquals(cantidadMotoresActivos, error.cantidadMotoresActivos());
        assertEquals("No se puede desactivar el área. Cantidad de motores activos: " + cantidadMotoresActivos,
                error.getMessage());
        assertTrue(area.activa());
    }

    @Test
    void rechazaUnRecuentoNegativoDeMotoresActivos() {
        Area area = Area.crear("BOD-01", "Bodega", null, null);

        assertThrows(IllegalArgumentException.class, () -> area.desactivar(-1));
        assertTrue(area.activa());
    }
}
