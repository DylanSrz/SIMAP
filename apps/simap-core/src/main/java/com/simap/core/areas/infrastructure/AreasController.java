package com.simap.core.areas.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.simap.core.areas.application.AreaNoEncontradaException;
import com.simap.core.areas.application.AreaPadreInactivaException;
import com.simap.core.areas.application.AreaPadreNoEncontradaException;
import com.simap.core.areas.application.CodigoAreaDuplicadoException;
import com.simap.core.areas.application.EntradaAreaInvalidaException;
import com.simap.core.areas.application.GestionarAreas;
import com.simap.core.areas.application.NombreAreaDuplicadoException;
import com.simap.core.areas.domain.Area;
import com.simap.core.areas.domain.AreaConMotoresActivosException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping(value = AreasController.RUTA, produces = MediaType.APPLICATION_JSON_VALUE)
@ApiResponse(responseCode = "401", description = "Bearer ausente, inválido o vencido")
@ApiResponse(responseCode = "403", description = "Falta el permiso AREA_GESTIONAR")
class AreasController {

    private static final Logger LOG = LoggerFactory.getLogger(AreasController.class);

    static final String RUTA = "/api/v1/areas";
    private static final Set<String> CAMPOS_CREACION = Set.of("codigo", "nombre", "descripcion", "areaPadreId");
    private static final Set<String> CAMPOS_RENOMBRADO = Set.of("nombre");

    private final GestionarAreas areas;

    AreasController(GestionarAreas areas) {
        this.areas = areas;
    }

    @PreAuthorize("hasAuthority('AREA_GESTIONAR')")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Crea un área")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true, content = @Content(schema = @Schema(implementation = CrearAreaSolicitud.class)))
    @ApiResponse(responseCode = "201", description = "Área creada", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Solicitud inválida")
    @ApiResponse(responseCode = "404", description = "Área padre inexistente")
    @ApiResponse(responseCode = "409", description = "Nombre o código duplicado, o área padre inactiva")
    ResponseEntity<AreaRespuesta> crear(@RequestBody JsonNode cuerpo) {
        validarCampos(cuerpo, CAMPOS_CREACION);
        var solicitud = new CrearAreaSolicitud(texto(cuerpo, "codigo", true), texto(cuerpo, "nombre", true),
                texto(cuerpo, "descripcion", false), idPadre(cuerpo));
        var respuesta = AreaRespuesta.desde(areas.crear(
                solicitud.codigo(), solicitud.nombre(), solicitud.descripcion(), solicitud.areaPadreId()));
        return ResponseEntity.created(URI.create(RUTA + "/" + respuesta.id())).body(respuesta);
    }

    @PreAuthorize("hasAuthority('AREA_GESTIONAR')")
    @GetMapping
    @Operation(summary = "Lista las áreas activas e inactivas en orden ascendente de identificador")
    @ApiResponse(responseCode = "200", description = "Listado de áreas", useReturnTypeSchema = true)
    List<AreaRespuesta> listar() {
        return areas.listar().stream().map(AreaRespuesta::desde).toList();
    }

    @PreAuthorize("hasAuthority('AREA_GESTIONAR')")
    @GetMapping("/{id}")
    @Operation(summary = "Consulta un área por su identificador")
    @ApiResponse(responseCode = "200", description = "Área encontrada", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Identificador inválido")
    @ApiResponse(responseCode = "404", description = "Área inexistente")
    AreaRespuesta consultar(@PathVariable long id) {
        return AreaRespuesta.desde(areas.consultar(id));
    }

    @PreAuthorize("hasAuthority('AREA_GESTIONAR')")
    @PatchMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Renombra un área")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true, content = @Content(schema = @Schema(implementation = RenombrarAreaSolicitud.class)))
    @ApiResponse(responseCode = "200", description = "Área renombrada", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Identificador o solicitud inválidos")
    @ApiResponse(responseCode = "404", description = "Área inexistente")
    @ApiResponse(responseCode = "409", description = "Nombre duplicado")
    AreaRespuesta renombrar(@PathVariable long id, @RequestBody JsonNode cuerpo) {
        validarCampos(cuerpo, CAMPOS_RENOMBRADO);
        var solicitud = new RenombrarAreaSolicitud(texto(cuerpo, "nombre", true));
        return AreaRespuesta.desde(areas.renombrar(id, solicitud.nombre()));
    }

    @PreAuthorize("hasAuthority('AREA_GESTIONAR')")
    @PatchMapping("/{id}/desactivar")
    @Operation(summary = "Desactiva un área sin motores activos")
    @ApiResponse(responseCode = "200", description = "Área inactiva", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Identificador inválido")
    @ApiResponse(responseCode = "404", description = "Área inexistente")
    @ApiResponse(responseCode = "409", description = "El área o sus descendientes tienen motores activos",
            content = @Content(schema = @Schema(implementation = MotoresActivosRespuesta.class)))
    AreaRespuesta desactivar(@PathVariable long id) {
        return AreaRespuesta.desde(areas.desactivar(id));
    }

    @ExceptionHandler({EntradaAreaInvalidaException.class, SolicitudAreaInvalidaException.class})
    ResponseEntity<ErrorRespuesta> entradaInvalida(IllegalArgumentException excepcion) {
        return error(HttpStatus.BAD_REQUEST, excepcion.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorRespuesta> cuerpoIlegible() {
        return error(HttpStatus.BAD_REQUEST, "Se requiere un cuerpo JSON válido.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorRespuesta> identificadorInvalido() {
        return error(HttpStatus.BAD_REQUEST, "El identificador del área debe ser un número entero positivo.");
    }

    @ExceptionHandler(AreaNoEncontradaException.class)
    ResponseEntity<ErrorRespuesta> areaInexistente() {
        return error(HttpStatus.NOT_FOUND, "No se encontró el área.");
    }

    @ExceptionHandler(AreaPadreNoEncontradaException.class)
    ResponseEntity<ErrorRespuesta> padreInexistente() {
        return error(HttpStatus.NOT_FOUND, "No se encontró el área padre.");
    }

    @ExceptionHandler(AreaPadreInactivaException.class)
    ResponseEntity<ErrorRespuesta> padreInactivo(AreaPadreInactivaException excepcion) {
        return error(HttpStatus.CONFLICT, excepcion.getMessage());
    }

    @ExceptionHandler(NombreAreaDuplicadoException.class)
    ResponseEntity<ErrorRespuesta> nombreDuplicado() {
        return error(HttpStatus.CONFLICT, "Ya existe un área con ese nombre.");
    }

    @ExceptionHandler(CodigoAreaDuplicadoException.class)
    ResponseEntity<ErrorRespuesta> codigoDuplicado() {
        return error(HttpStatus.CONFLICT, "Ya existe un área con ese código.");
    }

    @ExceptionHandler(AreaConMotoresActivosException.class)
    ResponseEntity<MotoresActivosRespuesta> motoresActivos(AreaConMotoresActivosException error) {
        long cantidad = error.cantidadMotoresActivos();
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new MotoresActivosRespuesta(
                "No se puede desactivar el área. Cantidad de motores activos: " + cantidad, cantidad));
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<ErrorRespuesta> errorInterno(RuntimeException excepcion) {
        if (excepcion instanceof AccessDeniedException || excepcion instanceof AuthenticationException) {
            throw excepcion;
        }
        LOG.error("Error inesperado al gestionar áreas", excepcion);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo completar la operación de áreas.");
    }

    private static ResponseEntity<ErrorRespuesta> error(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).body(new ErrorRespuesta(mensaje));
    }

    private static void validarCampos(JsonNode cuerpo, Set<String> permitidos) {
        if (cuerpo == null || !cuerpo.isObject()) {
            throw new SolicitudAreaInvalidaException("Se requiere un objeto JSON");
        }
        var campos = cuerpo.fieldNames();
        while (campos.hasNext()) {
            if (!permitidos.contains(campos.next())) {
                throw new SolicitudAreaInvalidaException("La solicitud contiene un campo desconocido");
            }
        }
    }

    private static String texto(JsonNode cuerpo, String campo, boolean requerido) {
        JsonNode valor = cuerpo.path(campo);
        if (!requerido && (valor.isMissingNode() || valor.isNull())) {
            return null;
        }
        if (!valor.isTextual()) {
            throw new SolicitudAreaInvalidaException("El campo " + campo + " debe ser texto");
        }
        return valor.textValue();
    }

    private static Long idPadre(JsonNode cuerpo) {
        JsonNode valor = cuerpo.path("areaPadreId");
        if (valor.isMissingNode() || valor.isNull()) {
            return null;
        }
        if (!valor.isIntegralNumber() || !valor.canConvertToLong()) {
            throw new SolicitudAreaInvalidaException("El identificador del área padre debe ser un número entero");
        }
        return valor.longValue();
    }

    private static final class SolicitudAreaInvalidaException extends IllegalArgumentException {

        private SolicitudAreaInvalidaException(String mensaje) {
            super(mensaje);
        }
    }

    record CrearAreaSolicitud(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String codigo,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nombre,
            String descripcion,
            Long areaPadreId) {}

    record RenombrarAreaSolicitud(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nombre) {}

    record AreaRespuesta(long id, String codigo, String nombre, String descripcion, Long areaPadreId, boolean activo) {

        static AreaRespuesta desde(Area area) {
            return new AreaRespuesta(area.id(), area.codigo(), area.nombre(), area.descripcion(),
                    area.areaPadreId(), area.activa());
        }
    }

    record ErrorRespuesta(String mensaje) {}

    record MotoresActivosRespuesta(String mensaje, long cantidadMotoresActivos) {}
}
