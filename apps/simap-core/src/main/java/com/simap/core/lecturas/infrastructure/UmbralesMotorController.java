package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.application.ConfigurarUmbralesMotor;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.UmbralesMotor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
class UmbralesMotorController {

    private final ConfigurarUmbralesMotor configurarUmbrales;

    UmbralesMotorController(ConfigurarUmbralesMotor configurarUmbrales) {
        this.configurarUmbrales = configurarUmbrales;
    }

    @GetMapping(
            value = "/api/v1/maquinas/{codigoInterno}/umbrales",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Consulta los umbrales de temperatura y humedad configurados para un motor")
    @ApiResponse(responseCode = "200", description = "Umbrales actuales del motor", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Código interno de máquina desconocido", content = @Content)
    ResponseEntity<UmbralesMotorRespuesta> consultar(@PathVariable String codigoInterno) {
        return ResponseEntity.of(configurarUmbrales.consultar(codigoInterno).map(UmbralesMotorRespuesta::desde));
    }

    @PutMapping(
            value = "/api/v1/maquinas/{codigoInterno}/umbrales",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Configura los umbrales de temperatura y humedad para marcar lecturas fuera de rango")
    @ApiResponse(responseCode = "200", description = "Umbrales actualizados correctamente", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Valores de umbrales inválidos")
    @ApiResponse(responseCode = "404", description = "Código interno de máquina desconocido", content = @Content)
    ResponseEntity<?> configurar(
            @PathVariable String codigoInterno,
            @RequestBody(required = false) ConfigurarUmbralesSolicitud solicitud) {
        if (solicitud == null) {
            return ResponseEntity.badRequest().body(new ErrorRespuesta("Se requiere el cuerpo JSON con los umbrales"));
        }
        UmbralesMotor umbrales;
        try {
            umbrales = new UmbralesMotor(
                    solicitud.temperaturaAlertaC(),
                    solicitud.temperaturaCriticaC(),
                    solicitud.humedadMaximaPct());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(new ErrorRespuesta(ex.getMessage()));
        }

        return configurarUmbrales.configurar(codigoInterno, umbrales)
                .map(maquina -> ResponseEntity.<Object>ok(UmbralesMotorRespuesta.desde(maquina)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    record ConfigurarUmbralesSolicitud(
            BigDecimal temperaturaAlertaC,
            BigDecimal temperaturaCriticaC,
            BigDecimal humedadMaximaPct) {}

    record UmbralesMotorRespuesta(
            String codigoInterno,
            BigDecimal temperaturaAlertaC,
            BigDecimal temperaturaCriticaC,
            BigDecimal humedadMaximaPct) {

        static UmbralesMotorRespuesta desde(MaquinaMonitoreada maquina) {
            return new UmbralesMotorRespuesta(
                    maquina.codigoInterno(),
                    maquina.umbrales().temperaturaAlertaC(),
                    maquina.umbrales().temperaturaCriticaC(),
                    maquina.umbrales().humedadMaximaPct());
        }
    }

    record ErrorRespuesta(String mensaje) {}
}
