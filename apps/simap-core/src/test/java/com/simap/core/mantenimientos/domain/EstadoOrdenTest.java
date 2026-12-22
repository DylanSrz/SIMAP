package com.simap.core.mantenimientos.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class EstadoOrdenTest {

    private static final Map<EstadoOrden, Set<EstadoOrden>> TRANSICIONES_VALIDAS = Map.of(
            EstadoOrden.PROGRAMADA, Set.of(EstadoOrden.ASIGNADA),
            EstadoOrden.ASIGNADA, Set.of(EstadoOrden.EN_EJECUCION),
            EstadoOrden.EN_EJECUCION, Set.of(EstadoOrden.FINALIZADA),
            EstadoOrden.FINALIZADA, Set.of(EstadoOrden.APROBADA, EstadoOrden.RECHAZADA),
            EstadoOrden.APROBADA, Set.of(),
            EstadoOrden.RECHAZADA, Set.of(EstadoOrden.EN_EJECUCION));

    @ParameterizedTest(name = "{0} -> {1} esperada={2}")
    @MethodSource("todasLasCombinaciones")
    void validaLas36CombinacionesDeTransiciones(EstadoOrden origen, EstadoOrden destino, boolean esperada) {
        assertEquals(esperada, origen.puedeTransicionarA(destino));
    }

    @Test
    void rechazaDestinoNulo() {
        for (EstadoOrden origen : EstadoOrden.values()) {
            assertFalse(origen.puedeTransicionarA(null));
        }
    }

    @Test
    void aprobadaEsEstadoTerminal() {
        assertEquals(Set.of(), EstadoOrden.APROBADA.transicionesPermitidas());
    }

    private static Stream<Arguments> todasLasCombinaciones() {
        List<Arguments> combinaciones = new ArrayList<>();
        for (EstadoOrden origen : EstadoOrden.values()) {
            Set<EstadoOrden> permitidos = TRANSICIONES_VALIDAS.get(origen);
            for (EstadoOrden destino : EstadoOrden.values()) {
                combinaciones.add(Arguments.of(origen, destino, permitidos.contains(destino)));
            }
        }
        return combinaciones.stream();
    }
}
