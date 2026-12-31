package com.simap.core.usuarios.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.simap.core.usuarios.application.AutenticarUsuario;
import com.simap.core.usuarios.application.AutenticarUsuario.Credenciales;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.Instant;

@RestController
class AutenticacionController {

    private static final Logger LOG = LoggerFactory.getLogger(AutenticacionController.class);
    private static final int MAXIMO_BYTES_CUERPO = 4096;

    private final AutenticarUsuario autenticar;
    private final ObjectReader lector;

    AutenticacionController(AutenticarUsuario autenticar, ObjectMapper mapper) {
        this.autenticar = autenticar;
        lector = mapper.reader()
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                .without(StreamReadFeature.INCLUDE_SOURCE_IN_LOCATION.mappedFeature());
    }

    @PostMapping(value = "/api/auth/login", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Inicia sesión con correo y contraseña",
            description = "Acepta un cuerpo JSON de hasta 4096 bytes. Las respuestas del login incluyen Cache-Control: no-store.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(schema = @Schema(implementation = Credenciales.class))))
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "Token de acceso emitido",
            content = @Content(schema = @Schema(implementation = TokenRespuesta.class)))
    @ApiResponse(responseCode = "400", description = "Solicitud JSON malformada o incompatible",
            content = @Content(schema = @Schema(implementation = ErrorRespuesta.class)))
    @ApiResponse(responseCode = "401", description = "Correo o contraseña incorrectos",
            content = @Content(schema = @Schema(implementation = ErrorRespuesta.class)))
    @ApiResponse(responseCode = "413", description = "El cuerpo supera el tamaño permitido",
            content = @Content(schema = @Schema(implementation = ErrorRespuesta.class)))
    @ApiResponse(responseCode = "415", description = "El tipo de contenido debe ser application/json",
            content = @Content)
    @ApiResponse(responseCode = "500", description = "Fallo operativo al iniciar sesión",
            content = @Content(schema = @Schema(implementation = ErrorRespuesta.class)))
    ResponseEntity<?> iniciarSesion(HttpServletRequest solicitud) {
        JsonNode cuerpo;
        try {
            byte[] bytes = solicitud.getInputStream().readNBytes(MAXIMO_BYTES_CUERPO + 1);
            if (bytes.length > MAXIMO_BYTES_CUERPO) {
                return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).cacheControl(CacheControl.noStore())
                        .body(new ErrorRespuesta("El cuerpo de la solicitud supera el tamaño permitido"));
            }
            cuerpo = lector.readTree(bytes);
        } catch (JsonProcessingException error) {
            return solicitudInvalida();
        } catch (IOException error) {
            LOG.error("Fallo operativo al leer la solicitud de inicio de sesión");
            return falloOperativo();
        }
        if (cuerpo == null || !cuerpo.isObject()
                || !cuerpo.path("correo").isTextual() || !cuerpo.path("contrasena").isTextual()) {
            return solicitudInvalida();
        }

        try {
            return autenticar.autenticar(new Credenciales(cuerpo.get("correo").textValue(),
                            cuerpo.get("contrasena").textValue()))
                    .<ResponseEntity<?>>map(token -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                            .body(new TokenRespuesta(token.valor(), "Bearer", token.expiraEn())))
                    .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore())
                            .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                            .body(new ErrorRespuesta("Correo o contraseña incorrectos")));
        } catch (RuntimeException error) {
            LOG.error("Fallo operativo al procesar el inicio de sesión");
            return falloOperativo();
        }
    }

    private static ResponseEntity<ErrorRespuesta> solicitudInvalida() {
        return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
                .body(new ErrorRespuesta("Se requiere un objeto JSON con correo y contrasena de tipo texto"));
    }

    private static ResponseEntity<ErrorRespuesta> falloOperativo() {
        return ResponseEntity.internalServerError().cacheControl(CacheControl.noStore())
                .body(new ErrorRespuesta("No se pudo iniciar sesión"));
    }

    record TokenRespuesta(String token, String tipoToken, Instant expiraEn) {

        @Override
        public String toString() {
            return "TokenRespuesta[tipoToken=" + tipoToken + ", expiraEn=" + expiraEn + "]";
        }
    }

    record ErrorRespuesta(String mensaje) {}
}
