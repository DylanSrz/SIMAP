package com.simap.core.lecturas.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "simap.lecturas.sse")
record LecturasSsePropiedades(
        long timeoutMs,
        int maxSuscriptoresPorMotor,
        long heartbeatMs) {

    LecturasSsePropiedades {
        if (timeoutMs < 0) {
            throw new IllegalArgumentException("simap.lecturas.sse.timeout-ms no puede ser negativo");
        }
        if (maxSuscriptoresPorMotor <= 0) {
            throw new IllegalArgumentException("simap.lecturas.sse.max-suscriptores-por-motor debe ser positivo");
        }
        if (heartbeatMs < 0) {
            throw new IllegalArgumentException("simap.lecturas.sse.heartbeat-ms no puede ser negativo");
        }
    }
}
