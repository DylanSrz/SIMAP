package com.simap.core.referencia.infrastructure;

import com.simap.core.referencia.application.ConsultarRequisitoManual;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasAuthority('MAQUINA_VER')")
@Profile("dev & !prod")
class MaquinaController {

    private final ConsultarRequisitoManual consulta;

    MaquinaController(ConsultarRequisitoManual consulta) {
        this.consulta = consulta;
    }

    @GetMapping(value = "/api/v1/referencia/maquinas/{codigo}/requisito-manual",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Consulta si la máquina tiene al menos un manual técnico")
    @ApiResponse(responseCode = "200", description = "Resultado de la consulta", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Código de máquina desconocido", content = @Content)
    ResponseEntity<ConsultarRequisitoManual.Resultado> consultar(@PathVariable String codigo) {
        return ResponseEntity.of(consulta.consultar(codigo));
    }
}
