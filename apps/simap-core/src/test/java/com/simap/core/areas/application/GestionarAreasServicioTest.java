package com.simap.core.areas.application;

import com.simap.core.areas.domain.Area;
import com.simap.core.areas.domain.AreaConMotoresActivosException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GestionarAreasServicioTest {

    private final RepositorioAreas repositorio = mock(RepositorioAreas.class);
    private final ConsultarMotoresActivosDeArea motoresActivos = mock(ConsultarMotoresActivosDeArea.class);
    private final GestionarAreas servicio = new GestionarAreasServicio(repositorio, motoresActivos);

    @Test
    void creaUnAreaSinDescripcionNiPadreConLosValoresNormalizados() {
        Area guardada = Area.reconstruir(42L, "Bod-01", "Bodega Central", null, null, true);
        when(repositorio.guardarNueva(any(Area.class))).thenReturn(guardada);

        Area resultado = servicio.crear(" \u00A0Bod-01 ", " Bodega Central\t", null, null);

        var nueva = ArgumentCaptor.forClass(Area.class);
        var ordenNombre = inOrder(repositorio);
        ordenNombre.verify(repositorio).existePorNombre("Bodega Central");
        ordenNombre.verify(repositorio).guardarNueva(any(Area.class));
        var ordenCodigo = inOrder(repositorio);
        ordenCodigo.verify(repositorio).existePorCodigo("Bod-01");
        ordenCodigo.verify(repositorio).guardarNueva(any(Area.class));
        verify(repositorio).guardarNueva(nueva.capture());
        verify(repositorio, never()).buscarPorId(anyLong());
        assertEquals("Bodega Central", nueva.getValue().nombre());
        assertEquals("Bod-01", nueva.getValue().codigo());
        assertNull(nueva.getValue().id());
        assertNull(nueva.getValue().descripcion());
        assertNull(nueva.getValue().areaPadreId());
        assertTrue(nueva.getValue().activa());
        assertSame(guardada, resultado);
        assertEquals(42L, resultado.id());
    }

    @Test
    void permiteCrearUnAreaConUnPadreActivo() {
        Area padre = Area.reconstruir(8L, "PL-01", "Planta", null, null, true);
        Area guardada = Area.reconstruir(42L, "BOD-01", "Bodega", "Acceso por el patio", 8L, true);
        when(repositorio.buscarPorId(8L)).thenReturn(Optional.of(padre));
        when(repositorio.guardarNueva(any(Area.class))).thenReturn(guardada);

        Area resultado = servicio.crear("BOD-01", "Bodega", "Acceso por el patio", 8L);

        var nueva = ArgumentCaptor.forClass(Area.class);
        var orden = inOrder(repositorio);
        orden.verify(repositorio).buscarPorId(8L);
        orden.verify(repositorio).guardarNueva(nueva.capture());
        assertEquals(8L, nueva.getValue().areaPadreId());
        assertEquals("Acceso por el patio", nueva.getValue().descripcion());
        assertSame(guardada, resultado);
    }

    @Test
    void rechazaLaCreacionSiElPadreEstaInactivo() {
        var padre = Area.reconstruir(8L, "PL-01", "Planta", null, null, false);
        when(repositorio.buscarPorId(8L)).thenReturn(Optional.of(padre));

        assertThrows(AreaPadreInactivaException.class, () -> servicio.crear("BOD-01", "Bodega", null, 8L));

        verify(repositorio, never()).guardarNueva(any());
    }

    @Test
    void rechazaLaCreacionSiElPadreNoExiste() {
        when(repositorio.buscarPorId(8L)).thenReturn(Optional.empty());

        assertThrows(AreaPadreNoEncontradaException.class, () -> servicio.crear("BOD-01", "Bodega", null, 8L));

        verify(repositorio, never()).guardarNueva(any());
    }

    @Test
    void rechazaLaCreacionSiElNombreYaExiste() {
        when(repositorio.existePorNombre("BODEGA")).thenReturn(true);

        assertThrows(NombreAreaDuplicadoException.class, () -> servicio.crear("BOD-01", " BODEGA ", null, null));

        verify(repositorio, never()).guardarNueva(any());
    }

    @Test
    void rechazaLaCreacionSiElCodigoYaExiste() {
        when(repositorio.existePorCodigo("Bod-01")).thenReturn(true);

        assertThrows(CodigoAreaDuplicadoException.class, () -> servicio.crear(" Bod-01 ", "Bodega", null, null));

        verify(repositorio, never()).guardarNueva(any());
    }

    @Test
    void aplicaLasValidacionesDeCreacionAntesDeConsultarLosPuertos() {
        assertThrows(IllegalArgumentException.class, () -> servicio.crear("BOD-01", " ", null, null));
        assertThrows(IllegalArgumentException.class, () -> servicio.crear("", "Bodega", null, null));
        assertThrows(IllegalArgumentException.class, () -> servicio.crear("BOD-01", "Bodega", null, 0L));

        verifyNoInteractions(repositorio, motoresActivos);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void consultaElAreaIndependientementeDeSuEstado(boolean activa) {
        Area existente = registrarArea(activa);

        assertSame(existente, servicio.consultar(42L));
    }

    @Test
    void comunicaQueElAreaConsultadaNoExiste() {
        when(repositorio.buscarPorId(42L)).thenReturn(Optional.empty());

        var error = assertThrows(AreaNoEncontradaException.class, () -> servicio.consultar(42L));

        assertEquals("No se encontró el área con identificador 42", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    void rechazaIdentificadoresInvalidosAntesDeConsultarPuertos(long areaId) {
        assertThrows(IllegalArgumentException.class, () -> servicio.consultar(areaId));
        assertThrows(IllegalArgumentException.class, () -> servicio.renombrar(areaId, "Almacén"));
        assertThrows(IllegalArgumentException.class, () -> servicio.desactivar(areaId));

        verifyNoInteractions(repositorio, motoresActivos);
    }

    @Test
    void listaAreasActivasEInactivasOrdenadasPorIdentificador() {
        Area activa = Area.reconstruir(42L, "BOD-02", "Almacén", null, null, true);
        Area inactiva = Area.reconstruir(8L, "BOD-01", "Bodega", null, null, false);
        when(repositorio.listar()).thenReturn(List.of(activa, inactiva));

        List<Area> areas = servicio.listar();

        assertEquals(List.of(inactiva, activa), areas);
        assertFalse(areas.getFirst().activa());
        assertTrue(areas.getLast().activa());
    }

    @Test
    void devuelveLaListaVaciaSiNoHayAreas() {
        when(repositorio.listar()).thenReturn(List.of());

        assertTrue(servicio.listar().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void renombraElAreaConservandoSusDatosYExcluyendolaDeLaBusqueda(boolean activa) {
        Area existente = registrarArea(activa);
        Area persistida = Area.reconstruir(42L, "BOD-01", "Almacén", "Patio", 8L, activa);
        when(repositorio.actualizarNombre(42L, "Almacén")).thenReturn(Optional.of(persistida));

        Area resultado = servicio.renombrar(42L, " \u00A0Almacén ");

        var orden = inOrder(repositorio);
        orden.verify(repositorio).existePorNombreExcluyendoArea("Almacén", 42L);
        orden.verify(repositorio).actualizarNombre(42L, "Almacén");
        assertSame(persistida, resultado);
        assertEquals("Almacén", resultado.nombre());
        assertEquals(existente.id(), resultado.id());
        assertEquals(existente.codigo(), resultado.codigo());
        assertEquals(existente.descripcion(), resultado.descripcion());
        assertEquals(existente.areaPadreId(), resultado.areaPadreId());
        assertEquals(existente.activa(), resultado.activa());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bodega", "BODEGA"})
    void admiteMantenerElNombreOActualizarSoloSuEscritura(String nombre) {
        registrarArea(true);
        Area persistida = Area.reconstruir(42L, "BOD-01", nombre, "Patio", 8L, true);
        when(repositorio.actualizarNombre(42L, nombre)).thenReturn(Optional.of(persistida));

        assertEquals(nombre, servicio.renombrar(42L, nombre).nombre());

        verify(repositorio).existePorNombreExcluyendoArea(nombre, 42L);
    }

    @Test
    void rechazaElNombreDeOtraAreaSinModificarLaOriginal() {
        Area existente = registrarArea(true);
        when(repositorio.existePorNombreExcluyendoArea("Almacén", 42L)).thenReturn(true);

        assertThrows(NombreAreaDuplicadoException.class, () -> servicio.renombrar(42L, "Almacén"));

        assertEquals("Bodega", existente.nombre());
        verify(repositorio, never()).actualizarNombre(anyLong(), anyString());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rechazaRenombrarConUnNombreInvalido(String nombre) {
        Area existente = registrarArea(true);

        assertThrows(IllegalArgumentException.class, () -> servicio.renombrar(42L, nombre));

        assertEquals("Bodega", existente.nombre());
        verify(repositorio, never()).existePorNombreExcluyendoArea(anyString(), anyLong());
        verify(repositorio, never()).actualizarNombre(anyLong(), anyString());
    }

    @Test
    void rechazaRenombrarUnAreaInexistente() {
        when(repositorio.buscarPorId(42L)).thenReturn(Optional.empty());

        assertThrows(AreaNoEncontradaException.class, () -> servicio.renombrar(42L, "Almacén"));

        verify(repositorio, never()).actualizarNombre(anyLong(), anyString());
    }

    @Test
    void informaQueElAreaNoExisteSiLaEscrituraDelNombreDevuelveVacio() {
        Area existente = registrarArea(true);
        when(repositorio.existePorNombreExcluyendoArea("Almacén", 42L)).thenReturn(false);
        when(repositorio.actualizarNombre(42L, "Almacén")).thenReturn(Optional.empty());

        assertThrows(AreaNoEncontradaException.class, () -> servicio.renombrar(42L, "Almacén"));

        verify(repositorio).actualizarNombre(42L, "Almacén");
        assertEquals("Bodega", existente.nombre());
    }

    @Test
    void devuelveElEstadoPersistidoSiElAreaFueDesactivadaAntesDeGuardarElNombre() {
        registrarArea(true);
        Area persistida = Area.reconstruir(42L, "BOD-01", "Almacén", "Patio", 8L, false);
        when(repositorio.actualizarNombre(42L, "Almacén")).thenReturn(Optional.of(persistida));

        assertFalse(servicio.renombrar(42L, "Almacén").activa());
    }

    @Test
    void desactivaUnAreaSinMotoresActivosYDevuelveElNombrePersistido() {
        registrarArea(true);
        when(motoresActivos.contarPorArea(42L)).thenReturn(0L);
        Area persistida = Area.reconstruir(42L, "BOD-01", "Almacén", "Patio", 8L, false);
        when(repositorio.marcarInactiva(42L)).thenReturn(Optional.of(persistida));

        Area resultado = servicio.desactivar(42L);

        var orden = inOrder(repositorio, motoresActivos);
        orden.verify(repositorio).buscarPorId(42L);
        orden.verify(motoresActivos).contarPorArea(42L);
        orden.verify(repositorio).marcarInactiva(42L);
        assertFalse(resultado.activa());
        assertEquals("Almacén", resultado.nombre());
        assertEquals(42L, resultado.id());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechazaDesactivarUnAreaConMotoresActivosEInformaLaCantidad(boolean activa) {
        Area existente = registrarArea(activa);
        when(motoresActivos.contarPorArea(42L)).thenReturn(3L);

        var error = assertThrows(AreaConMotoresActivosException.class, () -> servicio.desactivar(42L));

        assertEquals(3L, error.cantidadMotoresActivos());
        assertEquals(activa, existente.activa());
        verify(repositorio, never()).marcarInactiva(anyLong());
    }

    @Test
    void rechazaDesactivarUnAreaInexistenteAntesDeContarMotores() {
        when(repositorio.buscarPorId(42L)).thenReturn(Optional.empty());

        assertThrows(AreaNoEncontradaException.class, () -> servicio.desactivar(42L));

        verifyNoInteractions(motoresActivos);
        verify(repositorio, never()).marcarInactiva(anyLong());
    }

    @Test
    void rechazaDesactivarSiElPuertoDevuelveUnRecuentoNegativo() {
        Area existente = registrarArea(true);
        when(motoresActivos.contarPorArea(42L)).thenReturn(-1L);

        assertThrows(IllegalArgumentException.class, () -> servicio.desactivar(42L));

        assertTrue(existente.activa());
        verify(repositorio, never()).marcarInactiva(anyLong());
    }

    @Test
    void informaQueElAreaNoExisteSiLaEscrituraDeLaBajaDevuelveVacio() {
        Area existente = registrarArea(true);
        when(motoresActivos.contarPorArea(42L)).thenReturn(0L);
        when(repositorio.marcarInactiva(42L)).thenReturn(Optional.empty());

        assertThrows(AreaNoEncontradaException.class, () -> servicio.desactivar(42L));

        verify(motoresActivos).contarPorArea(42L);
        verify(repositorio).marcarInactiva(42L);
        assertTrue(existente.activa());
    }

    @Test
    void vuelveAContarMotoresPeroNoEscribeAlRepetirUnaDesactivacion() {
        Area activa = Area.reconstruir(42L, "BOD-01", "Bodega", "Patio", 8L, true);
        Area inactiva = Area.reconstruir(42L, "BOD-01", "Bodega", "Patio", 8L, false);
        when(repositorio.buscarPorId(42L)).thenReturn(Optional.of(activa), Optional.of(inactiva));
        when(repositorio.marcarInactiva(42L)).thenReturn(Optional.of(inactiva));

        assertFalse(servicio.desactivar(42L).activa());
        assertFalse(servicio.desactivar(42L).activa());

        verify(motoresActivos, times(2)).contarPorArea(42L);
        verify(repositorio).marcarInactiva(42L);
    }

    private Area registrarArea(boolean activa) {
        Area area = Area.reconstruir(42L, "BOD-01", "Bodega", "Patio", 8L, activa);
        when(repositorio.buscarPorId(42L)).thenReturn(Optional.of(area));
        return area;
    }
}
