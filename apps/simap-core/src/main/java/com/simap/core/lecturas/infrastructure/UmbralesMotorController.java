package com.simap.core.lecturas.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.simap.core.lecturas.application.ConfigurarUmbralesMotor;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Iterator;
import java.util.Set;

/**
 * Endpoints de consulta y configuración de umbrales por motor.
 * GET requiere MAQUINA_VER y PUT requiere MAQUINA_GESTIONAR.
 */
@RestController
class UmbralesMotorController {

    private static final String CAMPO_TEMP_ALERTA = "temperaturaAlertaC";
    private static final String CAMPO_TEMP_CRITICA = "temperaturaCriticaC";
    private static final String CAMPO_HUMEDAD_MAX = "humedadMaximaPct";
    private static final Set<String> CAMPOS_PERMITIDOS = Set.of(
            CAMPO_TEMP_ALERTA,
            CAMPO_TEMP_CRITICA,
            CAMPO_HUMEDAD_MAX);

    private final ConfigurarUmbralesMotor configurarUmbrales;

    UmbralesMotorController(ConfigurarUmbralesMotor configurarUmbrales) {
        this.configurarUmbrales = configurarUmbrales;
    }

    @PreAuthorize("hasAuthority('MAQUINA_VER')")
    @GetMapping(
            value = "/api/v1/maquinas/{codigoInterno}/umbrales",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Consulta los umbrales de temperatura y humedad configurados para un motor")
    @ApiResponse(responseCode = "200", description = "Umbrales actuales del motor", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Código interno de máquina inválido")
    @ApiResponse(responseCode = "401", description = "Bearer ausente, inválido o vencido")
    @ApiResponse(responseCode = "403", description = "Falta el permiso MAQUINA_VER")
    @ApiResponse(responseCode = "404", description = "Código interno de máquina desconocido", content = @Content)
    ResponseEntity<?> consultar(@PathVariable String codigoInterno) {
        try {
            return configurarUmbrales.consultar(codigoInterno)
                    .map(maquina -> ResponseEntity.<Object>ok(UmbralesMotorRespuesta.desde(maquina)))
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(new ErrorRespuesta(ex.getMessage()));
        }
    }

    @PreAuthorize("hasAuthority('MAQUINA_GESTIONAR')")
    @PutMapping(
            value = "/api/v1/maquinas/{codigoInterno}/umbrales",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Configura los umbrales de temperatura y humedad para marcar lecturas fuera de rango",
            description = "Los campos omitidos conservan su valor actual; para eliminar un umbral envíe explícitamente null.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true,
            content = @Content(schema = @Schema(implementation = ConfigurarUmbralesSolicitud.class)))
    @ApiResponse(responseCode = "200", description = "Umbrales actualizados correctamente", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Cuerpo vacío, campos desconocidos o valores de umbrales inválidos")
    @ApiResponse(responseCode = "401", description = "Bearer ausente, inválido o vencido")
    @ApiResponse(responseCode = "403", description = "Falta el permiso MAQUINA_GESTIONAR")
    @ApiResponse(responseCode = "404", description = "Código interno de máquina desconocido", content = @Content)
    ResponseEntity<?> configurar(
            @PathVariable String codigoInterno,
            @RequestBody(required = false) JsonNode cuerpo) {
        try {
            ConfigurarUmbralesMotor.CambioUmbrales cambio = parsearCambio(cuerpo);
            return configurarUmbrales.configurar(codigoInterno, cambio)
                    .map(maquina -> ResponseEntity.<Object>ok(UmbralesMotorRespuesta.desde(maquina)))
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(new ErrorRespuesta(ex.getMessage()));
        }
    }

    private static ConfigurarUmbralesMotor.CambioUmbrales parsearCambio(JsonNode cuerpo) {
        if (cuerpo == null || !cuerpo.isObject() || cuerpo.isEmpty()) {
            throw new IllegalArgumentException(
                    "Se requiere un objeto JSON con al menos un umbral "
                            + "(temperaturaAlertaC, temperaturaCriticaC o humedadMaximaPct)");
        }
        Iterator<String> nombres = cuerpo.fieldNames();
        while (nombres.hasNext()) {
            String campo = nombres.next();
            if (!CAMPOS_PERMITIDOS.contains(campo)) {
                throw new IllegalArgumentException("Campo de umbral no reconocido: " + campo);
            }
        }
        boolean actualizarAlerta = cuerpo.has(CAMPO_TEMP_ALERTA);
        boolean actualizarCritica = cuerpo.has(CAMPO_TEMP_CRITICA);
        boolean actualizarHumedad = cuerpo.has(CAMPO_HUMEDAD_MAX);

        BigDecimal alerta = actualizarAlerta ? leerDecimalNullable(cuerpo.get(CAMPO_TEMP_ALERTA), CAMPO_TEMP_ALERTA) : null;
        BigDecimal critica = actualizarCritica ? leerDecimalNullable(cuerpo.get(CAMPO_TEMP_CRITICA), CAMPO_TEMP_CRITICA) : null;
        BigDecimal humedad = actualizarHumedad ? leerDecimalNullable(cuerpo.get(CAMPO_HUMEDAD_MAX), CAMPO_HUMEDAD_MAX) : null;

        return new ConfigurarUmbralesMotor.CambioUmbrales(
                actualizarAlerta,
                alerta,
                actualizarCritica,
                critica,
                actualizarHumedad,
                humedad);
    }

    private static BigDecimal leerDecimalNullable(JsonNode nodo, String campo) {
        if (nodo == null || nodo.isNull()) {
            return null;
        }
        if (!nodo.isNumber()) {
            throw new IllegalArgumentException("El campo " + campo + " debe ser numérico o null");
        }
        return nodo.decimalValue();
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
