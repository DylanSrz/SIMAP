package com.simap.core.mantenimientos.domain;

import java.util.Set;

public enum EstadoOrden {
    PROGRAMADA {
        @Override
        public Set<EstadoOrden> transicionesPermitidas() {
            return Set.of(ASIGNADA);
        }
    },
    ASIGNADA {
        @Override
        public Set<EstadoOrden> transicionesPermitidas() {
            return Set.of(EN_EJECUCION);
        }
    },
    EN_EJECUCION {
        @Override
        public Set<EstadoOrden> transicionesPermitidas() {
            return Set.of(FINALIZADA);
        }
    },
    FINALIZADA {
        @Override
        public Set<EstadoOrden> transicionesPermitidas() {
            return Set.of(APROBADA, RECHAZADA);
        }
    },
    APROBADA {
        @Override
        public Set<EstadoOrden> transicionesPermitidas() {
            return Set.of();
        }
    },
    RECHAZADA {
        @Override
        public Set<EstadoOrden> transicionesPermitidas() {
            return Set.of(EN_EJECUCION);
        }
    };

    public abstract Set<EstadoOrden> transicionesPermitidas();

    public boolean puedeTransicionarA(EstadoOrden destino) {
        return destino != null && transicionesPermitidas().contains(destino);
    }
}
