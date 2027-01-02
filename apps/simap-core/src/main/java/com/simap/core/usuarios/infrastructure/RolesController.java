package com.simap.core.usuarios.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.simap.core.usuarios.application.EntradaRolInvalidaException;
import com.simap.core.usuarios.application.GestionarRoles;
import com.simap.core.usuarios.application.NombreRolDuplicadoException;
import com.simap.core.usuarios.application.RolConUsuariosAsociadosException;
import com.simap.core.usuarios.application.RolNoEncontradoException;
import com.simap.core.usuarios.application.SinGestorActivoException;
import com.simap.core.usuarios.domain.Permiso;
import com.simap.core.usuarios.domain.Rol;
import com.simap.core.usuarios.domain.RolDeSistemaException;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping(value = "/api/v1", produces = MediaType.APPLICATION_JSON_VALUE)
@ApiResponse(responseCode = "401", description = "Bearer ausente, inválido o vencido")
@ApiResponse(responseCode = "403", description = "Falta el permiso ROL_GESTIONAR")
class RolesController {

    private static final Logger LOG = LoggerFactory.getLogger(RolesController.class);
    private static final Set<String> CAMPOS_CREACION = Set.of("nombre", "descripcion", "permisos");
    private static final Set<String> CAMPOS_EDICION = Set.of("nombre", "descripcion", "permisos", "activo");

    private final GestionarRoles roles;

    RolesController(GestionarRoles roles) {
        this.roles = roles;
    }

    @PreAuthorize("hasAuthority('ROL_GESTIONAR')")
    @GetMapping("/roles")
    @Operation(summary = "Lista los roles activos e inactivos con sus permisos")
    @ApiResponse(responseCode = "200", description = "Listado de roles", useReturnTypeSchema = true)
    List<RolRespuesta> listar() {
        return roles.listar().stream().map(RolRespuesta::desde).toList();
    }

    @PreAuthorize("hasAuthority('ROL_GESTIONAR')")
    @GetMapping("/roles/{id}")
    @Operation(summary = "Consulta un rol por su identificador")
    @ApiResponse(responseCode = "200", description = "Rol encontrado", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Identificador inválido")
    @ApiResponse(responseCode = "404", description = "Rol inexistente")
    RolRespuesta consultar(@PathVariable long id) {
        return RolRespuesta.desde(roles.consultar(id));
    }

    @PreAuthorize("hasAuthority('ROL_GESTIONAR')")
    @PostMapping(value = "/roles", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Crea un rol activo",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(schema = @Schema(implementation = CrearRolSolicitud.class))))
    @ApiResponse(responseCode = "201", description = "Rol creado", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Solicitud inválida")
    @ApiResponse(responseCode = "409", description = "Nombre duplicado o ausencia de un gestor activo")
    ResponseEntity<RolRespuesta> crear(@RequestBody JsonNode cuerpo) {
        validarCampos(cuerpo, CAMPOS_CREACION);
        var solicitud = new CrearRolSolicitud(texto(cuerpo, "nombre"), texto(cuerpo, "descripcion"), permisos(cuerpo));
        var respuesta = RolRespuesta.desde(roles.crear(solicitud.nombre(), solicitud.descripcion(), solicitud.permisos()));
        return ResponseEntity.created(URI.create("/api/v1/roles/" + respuesta.id())).body(respuesta);
    }

    @PreAuthorize("hasAuthority('ROL_GESTIONAR')")
    @PutMapping(value = "/roles/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Reemplaza el nombre, la descripción, el estado y los permisos de un rol",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(schema = @Schema(implementation = EditarRolSolicitud.class))))
    @ApiResponse(responseCode = "200", description = "Rol actualizado", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Identificador o solicitud inválidos")
    @ApiResponse(responseCode = "404", description = "Rol inexistente")
    @ApiResponse(responseCode = "409", description = "Rol de sistema, plantilla con usuarios asociados, nombre "
            + "duplicado o ausencia de un gestor activo")
    RolRespuesta editar(@PathVariable long id, @RequestBody JsonNode cuerpo) {
        validarCampos(cuerpo, CAMPOS_EDICION);
        JsonNode activo = cuerpo.path("activo");
        if (!activo.isBoolean()) {
            throw new SolicitudRolInvalidaException("El campo activo debe ser un booleano");
        }
        var solicitud = new EditarRolSolicitud(texto(cuerpo, "nombre"), texto(cuerpo, "descripcion"),
                activo.booleanValue(), permisos(cuerpo));
        return RolRespuesta.desde(roles.editar(
                id, solicitud.nombre(), solicitud.descripcion(), solicitud.activo(), solicitud.permisos()));
    }

    @PreAuthorize("hasAuthority('ROL_GESTIONAR')")
    @DeleteMapping("/roles/{id}")
    @Operation(summary = "Elimina un rol configurable sin usuarios asociados")
    @ApiResponse(responseCode = "204", description = "Rol eliminado", content = @Content)
    @ApiResponse(responseCode = "400", description = "Identificador inválido")
    @ApiResponse(responseCode = "404", description = "Rol inexistente")
    @ApiResponse(responseCode = "409", description = "Rol protegido, con usuarios asociados o sin gestor activo")
    ResponseEntity<Void> eliminar(@PathVariable long id) {
        roles.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAuthority('ROL_GESTIONAR')")
    @GetMapping("/permisos")
    @Operation(summary = "Lista el catálogo fijo de permisos")
    @ApiResponse(responseCode = "200", description = "Catálogo de permisos", useReturnTypeSchema = true)
    List<PermisoRespuesta> listarPermisos() {
        return roles.listarPermisos().stream().map(PermisoRespuesta::desde).toList();
    }

    @ExceptionHandler({EntradaRolInvalidaException.class, SolicitudRolInvalidaException.class})
    ResponseEntity<ErrorRespuesta> entradaInvalida(IllegalArgumentException error) {
        return responderError(HttpStatus.BAD_REQUEST, error.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorRespuesta> cuerpoIlegible() {
        return responderError(HttpStatus.BAD_REQUEST, "Se requiere un cuerpo JSON válido.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorRespuesta> identificadorInvalido() {
        return responderError(HttpStatus.BAD_REQUEST, "El identificador del rol debe ser un número entero positivo.");
    }

    @ExceptionHandler(RolNoEncontradoException.class)
    ResponseEntity<ErrorRespuesta> rolInexistente() {
        return responderError(HttpStatus.NOT_FOUND, "No se encontró el rol.");
    }

    @ExceptionHandler(NombreRolDuplicadoException.class)
    ResponseEntity<ErrorRespuesta> nombreDuplicado() {
        return responderError(HttpStatus.CONFLICT, "Ya existe un rol con ese nombre.");
    }

    @ExceptionHandler({RolDeSistemaException.class, RolConUsuariosAsociadosException.class, SinGestorActivoException.class})
    ResponseEntity<ErrorRespuesta> conflictoDeNegocio(IllegalStateException error) {
        return responderError(HttpStatus.CONFLICT, error.getMessage());
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<ErrorRespuesta> errorInterno(RuntimeException error) {
        if (error instanceof AccessDeniedException || error instanceof AuthenticationException) {
            throw error;
        }
        registrarFallo(error);
        return responderError(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo completar la operación de roles.");
    }

    private static void registrarFallo(RuntimeException error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql) {
                String estado = sql.getSQLState();
                if (estado != null && estado.matches("[A-Z0-9]{5}")) {
                    LOG.error("Error inesperado al gestionar roles (SQLState {})", estado);
                    return;
                }
            }
        }
        LOG.error("Error inesperado al gestionar roles");
    }

    private static ResponseEntity<ErrorRespuesta> responderError(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).body(new ErrorRespuesta(mensaje));
    }

    private static void validarCampos(JsonNode cuerpo, Set<String> permitidos) {
        if (cuerpo == null || !cuerpo.isObject()) {
            throw new SolicitudRolInvalidaException("Se requiere un objeto JSON");
        }
        var campos = cuerpo.fieldNames();
        while (campos.hasNext()) {
            if (!permitidos.contains(campos.next())) {
                throw new SolicitudRolInvalidaException("La solicitud contiene un campo desconocido");
            }
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        JsonNode valor = cuerpo.path(campo);
        if (!valor.isTextual()) {
            throw new SolicitudRolInvalidaException("El campo " + campo + " debe ser texto");
        }
        return valor.textValue();
    }

    private static Set<String> permisos(JsonNode cuerpo) {
        JsonNode arreglo = cuerpo.path("permisos");
        if (!arreglo.isArray()) {
            throw new SolicitudRolInvalidaException("El campo permisos debe ser un arreglo de códigos");
        }
        Set<String> codigos = new HashSet<>();
        for (JsonNode codigo : arreglo) {
            if (!codigo.isTextual()) {
                throw new SolicitudRolInvalidaException("Los códigos de permiso deben ser texto");
            }
            codigos.add(codigo.textValue());
        }
        return codigos;
    }

    private static final class SolicitudRolInvalidaException extends IllegalArgumentException {

        private SolicitudRolInvalidaException(String mensaje) {
            super(mensaje);
        }
    }

    record CrearRolSolicitud(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nombre,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String descripcion,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Set<String> permisos) {}

    record EditarRolSolicitud(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nombre,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String descripcion,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean activo,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Set<String> permisos) {}

    record RolRespuesta(long id, String nombre, String descripcion, boolean activo,
                        @Schema(accessMode = Schema.AccessMode.READ_ONLY) boolean esSistema,
                        @Schema(accessMode = Schema.AccessMode.READ_ONLY) boolean esPlantilla,
                        List<String> permisos) {

        static RolRespuesta desde(Rol rol) {
            return new RolRespuesta(rol.id(), rol.nombre(), rol.descripcion(), rol.activo(), rol.esSistema(),
                    rol.esPlantilla(), rol.permisos().stream().sorted().toList());
        }
    }

    record PermisoRespuesta(String codigo, String modulo, String descripcion) {

        static PermisoRespuesta desde(Permiso permiso) {
            return new PermisoRespuesta(permiso.codigo(), permiso.modulo(), permiso.descripcion());
        }
    }

    record ErrorRespuesta(String mensaje) {}
}
