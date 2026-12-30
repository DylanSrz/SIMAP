package com.simap.core.lecturas.domain;

import java.util.List;

public record PaginaLecturas(
        List<LecturaRegistrada> elementos,
        int pagina,
        int tamano,
        long totalElementos) {

    public PaginaLecturas {
        if (pagina < 0) {
            throw new IllegalArgumentException("El número de página no puede ser negativo");
        }
        if (tamano < ConsultaLecturasHistoricas.TAMANO_MIN || tamano > ConsultaLecturasHistoricas.TAMANO_MAX) {
            throw new IllegalArgumentException(
                    "El tamaño de página debe estar entre "
                            + ConsultaLecturasHistoricas.TAMANO_MIN + " y " + ConsultaLecturasHistoricas.TAMANO_MAX);
        }
        if (totalElementos < 0) {
            throw new IllegalArgumentException("El total de elementos no puede ser negativo");
        }
        elementos = elementos == null ? List.of() : List.copyOf(elementos);
        if (elementos.size() > tamano) {
            throw new IllegalArgumentException("La cantidad de elementos no puede superar el tamaño de página");
        }
        if (elementos.size() > totalElementos) {
            throw new IllegalArgumentException("La cantidad de elementos no puede superar el total de elementos");
        }
    }

    public long totalPaginas() {
        if (totalElementos == 0) {
            return 0;
        }
        return (totalElementos + tamano - 1) / tamano;
    }

    public boolean tieneSiguiente() {
        return totalElementos > 0 && ((long) pagina + 1L) * tamano < totalElementos;
    }

    public boolean tieneAnterior() {
        return pagina > 0;
    }
}
