package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.application.ConsultarLecturasRecientes;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@PreAuthorize("hasAuthority('MAQUINA_VER')")
@Profile("dev & !prod")
class LecturasDemoController {

    private final ConsultarLecturasRecientes consulta;

    LecturasDemoController(ConsultarLecturasRecientes consulta) {
        this.consulta = consulta;
    }

    @GetMapping(value = "/api/v1/lecturas/recientes", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Lista las lecturas MQTT recientes guardadas en PostgreSQL (solo desarrollo)")
    List<LecturaRespuesta> listarRecientes() {
        return consulta.listar().stream()
                .map(LecturaRespuesta::desde)
                .toList();
    }

    record LecturaRespuesta(
            String deviceId,
            String codigoMotor,
            BigDecimal temperaturaC,
            BigDecimal humedadRelativaPct,
            Instant registradoEn,
            Instant recibidoEn,
            String origen,
            boolean fueraDeRango,
            Map<String, Object> extra) {

        static LecturaRespuesta desde(LecturaRegistrada registrada) {
            LecturaSensor lectura = registrada.lectura();
            return new LecturaRespuesta(
                    lectura.deviceId(),
                    lectura.codigoMotor(),
                    lectura.temperaturaC(),
                    lectura.humedadRelativaPct(),
                    lectura.registradoEn(),
                    lectura.recibidoEn(),
                    lectura.origen().name(),
                    registrada.fueraDeRango(),
                    lectura.extra());
        }
    }
}
