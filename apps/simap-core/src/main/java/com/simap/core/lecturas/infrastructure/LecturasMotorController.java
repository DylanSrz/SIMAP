package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.application.ConsultarLecturasMotor;
import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.OrdenLecturas;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

/**
 * Endpoints de consulta de lecturas históricas, lectura actual y flujo en tiempo real (SSE) por motor.
 * Los tres GET requieren MAQUINA_VER. El vencimiento del JWT limita la admisión de eventos SSE.
 */
@RestController
class LecturasMotorController {

    private final ConsultarLecturasMotor consultarLecturas;
    private final BrokerLecturasSse brokerSse;

    LecturasMotorController(ConsultarLecturasMotor consultarLecturas, BrokerLecturasSse brokerSse) {
        this.consultarLecturas = consultarLecturas;
        this.brokerSse = brokerSse;
    }

    @PreAuthorize("hasAuthority('MAQUINA_VER')")
    @GetMapping(
            value = "/api/v1/maquinas/{codigoInterno}/lecturas",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Consulta las lecturas históricas de un motor por rango de fechas (paginado)",
            description = "Devuelve la serie paginada de lecturas de temperatura y humedad. "
                    + "Los parámetros 'desde' y 'hasta' aceptan fechas ISO-8601 con zona horaria (ej. 2026-12-27T15:30:00Z).")
    @ApiResponse(
            responseCode = "200",
            description = "Serie paginada de lecturas del motor",
            content = @Content(schema = @Schema(implementation = LecturaMotorRespuesta.PaginaRespuesta.class)))
    @ApiResponse(responseCode = "400", description = "Código de motor, rango de fechas o parámetros de paginación inválidos")
    @ApiResponse(responseCode = "401", description = "Bearer ausente, inválido o vencido")
    @ApiResponse(responseCode = "403", description = "Falta el permiso MAQUINA_VER")
    @ApiResponse(responseCode = "404", description = "Código interno de máquina desconocido", content = @Content)
    ResponseEntity<?> consultarHistorico(
            @PathVariable String codigoInterno,
            @Parameter(description = "Inicio del rango (inclusivo), ISO-8601 con zona horaria")
            @RequestParam(required = false) String desde,
            @Parameter(description = "Fin del rango (inclusivo), ISO-8601 con zona horaria")
            @RequestParam(required = false) String hasta,
            @Parameter(description = "Número de página (base 0)")
            @RequestParam(required = false) Integer pagina,
            @Parameter(description = "Cantidad de lecturas por página (1 a 200, por defecto 50)")
            @RequestParam(required = false) Integer tamano,
            @Parameter(description = "Orden cronológico por registradoEn: DESC (por defecto) o ASC")
            @RequestParam(required = false) String orden) {
        try {
            Instant desdeInstante = parsearInstante(desde, "desde");
            Instant hastaInstante = parsearInstante(hasta, "hasta");
            OrdenLecturas ordenLecturas = OrdenLecturas.desdeTexto(orden);
            var consulta = ConsultaLecturasHistoricas.conValoresPorDefecto(
                    codigoInterno,
                    desdeInstante,
                    hastaInstante,
                    pagina,
                    tamano,
                    ordenLecturas);

            return consultarLecturas.consultarHistorico(consulta)
                    .map(resultado -> ResponseEntity.<Object>ok(
                            LecturaMotorRespuesta.PaginaRespuesta.desde(consulta, resultado)))
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(new ErrorRespuesta(ex.getMessage()));
        }
    }

    @PreAuthorize("hasAuthority('MAQUINA_VER')")
    @GetMapping(
            value = "/api/v1/maquinas/{codigoInterno}/lecturas/actual",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Consulta la última lectura registrada y los umbrales actuales de un motor",
            description = "Si el motor existe pero todavía no ha recibido lecturas, devuelve 'lectura: null'.")
    @ApiResponse(
            responseCode = "200",
            description = "Estado actual y última lectura del motor",
            content = @Content(schema = @Schema(implementation = LecturaMotorRespuesta.LecturaActualRespuesta.class)))
    @ApiResponse(responseCode = "400", description = "Código interno de máquina inválido")
    @ApiResponse(responseCode = "401", description = "Bearer ausente, inválido o vencido")
    @ApiResponse(responseCode = "403", description = "Falta el permiso MAQUINA_VER")
    @ApiResponse(responseCode = "404", description = "Código interno de máquina desconocido", content = @Content)
    ResponseEntity<?> consultarActual(@PathVariable String codigoInterno) {
        try {
            return consultarLecturas.consultarActual(codigoInterno)
                    .map(actual -> ResponseEntity.<Object>ok(
                            LecturaMotorRespuesta.LecturaActualRespuesta.desde(actual)))
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(new ErrorRespuesta(ex.getMessage()));
        }
    }

    @PreAuthorize("hasAuthority('MAQUINA_VER')")
    @GetMapping(
            value = "/api/v1/maquinas/{codigoInterno}/lecturas/stream",
            produces = {MediaType.TEXT_EVENT_STREAM_VALUE, MediaType.APPLICATION_JSON_VALUE})
    @Operation(
            summary = "Suscribe a las lecturas en tiempo real de un motor mediante Server-Sent Events (SSE)",
            description = "Envía un evento inicial 'conectado' con el estado actual del motor y luego un evento "
                    + "'lectura' cada vez que se confirma en PostgreSQL una lectura MQTT válida. "
                    + "El JWT autenticado limita la vigencia de la suscripción.")
    @ApiResponse(
            responseCode = "200",
            description = "Flujo SSE activo con eventos 'conectado' y 'lectura'",
            content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE))
    @ApiResponse(responseCode = "400", description = "Código de máquina inválido o solicitud Bearer inválida")
    @ApiResponse(responseCode = "401", description = "Bearer ausente, inválido o vencido antes de abrir el stream")
    @ApiResponse(responseCode = "403", description = "Falta el permiso MAQUINA_VER")
    @ApiResponse(responseCode = "404", description = "Código interno de máquina desconocido", content = @Content)
    @ApiResponse(responseCode = "503", description = "Límite de conexiones SSE alcanzado o servicio en apagado")
    ResponseEntity<?> suscribirStream(@PathVariable String codigoInterno,
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        if (jwt == null || jwt.getExpiresAt() == null) {
            throw new InvalidBearerTokenException("Token de acceso inválido");
        }
        try {
            return brokerSse.suscribir(codigoInterno, jwt.getExpiresAt(),
                            () -> consultarLecturas.consultarActual(codigoInterno))
                    .<ResponseEntity<?>>map(emisor -> ResponseEntity.ok()
                            .contentType(MediaType.TEXT_EVENT_STREAM)
                            .header("Cache-Control", "no-cache")
                            .header("X-Accel-Buffering", "no")
                            .body(emisor))
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (BrokerLecturasSse.VigenciaSseAgotadaException ex) {
            throw new InvalidBearerTokenException("Token de acceso vencido");
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ErrorRespuesta(ex.getMessage()));
        } catch (BrokerLecturasSse.LimiteSuscriptoresSseException
                 | BrokerLecturasSse.ServicioApagandoseException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ErrorRespuesta(ex.getMessage()));
        }
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorRespuesta> manejarParametroInvalido(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ErrorRespuesta("Valor inválido para el parámetro '" + ex.getName() + "'"));
    }

    private static Instant parsearInstante(String valor, String nombreParametro) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(valor.trim()).toInstant();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(
                    "Formato de fecha inválido para '" + nombreParametro
                            + "'. Use ISO-8601 con zona horaria (ej. 2026-12-27T15:30:00Z)");
        }
    }

    record ErrorRespuesta(String mensaje) {}
}
