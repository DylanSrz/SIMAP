package com.simap.core.areas.infrastructure;

import com.simap.core.areas.application.AreaNoEncontradaException;
import com.simap.core.areas.application.AreaPadreInactivaException;
import com.simap.core.areas.application.AreaPadreNoEncontradaException;
import com.simap.core.areas.application.CodigoAreaDuplicadoException;
import com.simap.core.areas.application.ConsultarMotoresActivosDeArea;
import com.simap.core.areas.application.GestionarAreas;
import com.simap.core.areas.application.GestionarAreasServicio;
import com.simap.core.areas.application.NombreAreaDuplicadoException;
import com.simap.core.areas.application.RepositorioAreas;
import com.simap.core.areas.domain.Area;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
class AreasControllerTest {

    private static final String RUTA = "/api/v1/areas";
    private final GestionarAreas areas = mock(GestionarAreas.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ControladorDePrueba(areas)).build();

    @Test
    void creaUnAreaConLosCamposOpcionalesYDevuelveSuUbicacion() throws Exception {
        when(areas.crear("BOD-01", "Bodega", "Patio", 8L))
                .thenReturn(Area.reconstruir(42L, "BOD-01", "Bodega", "Patio", 8L, true));

        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content("""
                        {"codigo":"BOD-01","nombre":"Bodega","descripcion":"Patio","areaPadreId":8}
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", RUTA + "/42"))
                .andExpect(content().json("""
                        {"id":42,"codigo":"BOD-01","nombre":"Bodega","descripcion":"Patio","areaPadreId":8,"activo":true}
                        """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"codigo\":\"BOD-01\",\"nombre\":\"Bodega\"}",
            "{\"codigo\":\"BOD-01\",\"nombre\":\"Bodega\",\"descripcion\":null,\"areaPadreId\":null}"
    })
    void permiteOmitirLosCamposOpcionalesOEnviarlosComoNulos(String cuerpo) throws Exception {
        when(areas.crear("BOD-01", "Bodega", null, null))
                .thenReturn(Area.reconstruir(42L, "BOD-01", "Bodega", null, null, true));

        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(content().json("""
                        {"id":42,"codigo":"BOD-01","nombre":"Bodega","descripcion":null,"areaPadreId":null,"activo":true}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void listaAmbosEstadosEnElOrdenDelCasoDeUso() throws Exception {
        when(areas.listar()).thenReturn(List.of(
                Area.reconstruir(8L, "PL-01", "Planta", null, null, true),
                Area.reconstruir(42L, "BOD-01", "Bodega", "Patio", 8L, false)));

        mvc.perform(get(RUTA))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [
                          {"id":8,"codigo":"PL-01","nombre":"Planta","descripcion":null,"areaPadreId":null,"activo":true},
                          {"id":42,"codigo":"BOD-01","nombre":"Bodega","descripcion":"Patio","areaPadreId":8,"activo":false}
                        ]
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void consultaUnAreaInactiva() throws Exception {
        when(areas.consultar(42L)).thenReturn(Area.reconstruir(42L, "BOD-01", "Bodega", "Patio", null, false));

        mvc.perform(get(RUTA + "/42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.activo").value(false));
    }

    @Test
    void renombraYDevuelveElAreaActualizada() throws Exception {
        when(areas.renombrar(42L, "Almacén")).thenReturn(Area.reconstruir(42L, "BOD-01", "Almacén", "Patio", 8L, true));

        mvc.perform(patch(RUTA + "/42").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombre":"Almacén"}
                        """))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"id":42,"codigo":"BOD-01","nombre":"Almacén","descripcion":"Patio","areaPadreId":8,"activo":true}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void desactivaYDevuelveElAreaInactiva() throws Exception {
        when(areas.desactivar(42L)).thenReturn(Area.reconstruir(42L, "BOD-01", "Bodega", null, null, false));

        mvc.perform(patch(RUTA + "/42/desactivar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.activo").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "[]", "{}", "{\"codigo\":1,\"nombre\":\"Bodega\"}",
            "{\"codigo\":\"BOD-01\",\"nombre\":\"Bodega\",\"areaPadreId\":1.5}",
            "{\"codigo\":\"BOD-01\",\"nombre\":\"Bodega\",\"areaPadreId\":9223372036854775808}",
            "{\"codigo\":\"BOD-01\",\"nombre\":\"Bodega\",\"descripcion\":true}"})
    void rechazaCuerposDeCreacionInvalidos(String cuerpo) throws Exception {
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").isString());
        verifyNoInteractions(areas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"nombre\":null}", "{\"nombre\":\"Bodega\",\"activo\":false}"})
    void rechazaSolicitudesQueNoIndicanExclusivamenteUnNombre(String cuerpo) throws Exception {
        mvc.perform(patch(RUTA + "/42").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").isString());
        verifyNoInteractions(areas);
    }

    @Test
    void traduceLaValidacionDeAplicacionYLosIdentificadoresNoNumericos() throws Exception {
        var servicio = new GestionarAreasServicio(mock(RepositorioAreas.class), mock(ConsultarMotoresActivosDeArea.class));
        var mvcConServicio = MockMvcBuilders.standaloneSetup(new ControladorDePrueba(servicio)).build();

        mvcConServicio.perform(get(RUTA + "/texto"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El identificador del área debe ser un número entero positivo."));
        mvcConServicio.perform(get(RUTA + "/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El identificador del área debe ser positivo"));
        mvcConServicio.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content("""
                        {"codigo":"BOD-01","nombre":" "}
                        """)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Se requiere el nombre del área"));
    }

    @Test
    void explicaLosErroresDelCuerpoSinRepetirDatosDeEntrada() throws Exception {
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Se requiere un cuerpo JSON válido."));
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content("""
                        {"codigo":1,"nombre":"Bodega"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El campo codigo debe ser texto"));
        mvc.perform(patch(RUTA + "/42").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombre":"Bodega","campoPrivado":false}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("La solicitud contiene un campo desconocido"));
        verifyNoInteractions(areas);
    }

    @Test
    void distingueAreaInexistenteDePadreInexistente() throws Exception {
        when(areas.consultar(42L)).thenThrow(new AreaNoEncontradaException(42L));
        when(areas.renombrar(42L, "Almacén")).thenThrow(new AreaNoEncontradaException(42L));
        when(areas.desactivar(42L)).thenThrow(new AreaNoEncontradaException(42L));
        when(areas.crear("BOD-01", "Bodega", null, 8L)).thenThrow(new AreaPadreNoEncontradaException(8L));

        mvc.perform(get(RUTA + "/42"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.mensaje").value("No se encontró el área."));
        mvc.perform(patch(RUTA + "/42").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombre":"Almacén"}
                        """)).andExpect(status().isNotFound());
        mvc.perform(patch(RUTA + "/42/desactivar")).andExpect(status().isNotFound());
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content("""
                        {"codigo":"BOD-01","nombre":"Bodega","areaPadreId":8}
                        """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("No se encontró el área padre."));
    }

    @Test
    void crearBajoUnPadreInactivoDevuelveConflicto() throws Exception {
        when(areas.crear("BOD-01", "Bodega", null, 8L)).thenThrow(new AreaPadreInactivaException());

        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content("""
                        {"codigo":"BOD-01","nombre":"Bodega","areaPadreId":8}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("No se puede crear una subárea bajo un área padre inactiva."));
    }

    @Test
    void traduceDuplicadosSinExponerLaCausaJdbc() throws Exception {
        var nombreDuplicado = new NombreAreaDuplicadoException("Bodega");
        nombreDuplicado.initCause(new DataIntegrityViolationException("SQL interno de PostgreSQL"));
        when(areas.crear("BOD-01", "Bodega", null, null)).thenThrow(nombreDuplicado);
        when(areas.crear("BOD-01", "Almacén", null, null)).thenThrow(new CodigoAreaDuplicadoException("BOD-01"));
        when(areas.renombrar(42L, "Bodega")).thenThrow(nombreDuplicado);

        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content("""
                        {"codigo":"BOD-01","nombre":"Bodega"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(content().json("""
                        {"mensaje":"Ya existe un área con ese nombre."}
                        """, JsonCompareMode.STRICT));
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content("""
                        {"codigo":"BOD-01","nombre":"Almacén"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Ya existe un área con ese código."));
        mvc.perform(patch(RUTA + "/42").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombre":"Bodega"}
                        """)).andExpect(status().isConflict());
    }

    @Test
    void informaLaCantidadExactaDeMotoresActivos() throws Exception {
        doAnswer(invocacion -> {
            Area.reconstruir(42L, "BOD-01", "Bodega", null, null, true).desactivar(3_000_000_000L);
            throw new AssertionError("El dominio debe rechazar la baja");
        }).when(areas).desactivar(42L);

        mvc.perform(patch(RUTA + "/42/desactivar"))
                .andExpect(status().isConflict())
                .andExpect(content().json("""
                        {
                          "mensaje":"No se puede desactivar el área. Cantidad de motores activos: 3000000000",
                          "cantidadMotoresActivos":3000000000
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void registraUnaFallaJdbcYDevuelveUnErrorGenerico(CapturedOutput salida) throws Exception {
        when(areas.consultar(42L)).thenThrow(new DataIntegrityViolationException(
                "SELECT id FROM area", new IllegalStateException("Detalle privado del controlador JDBC")));

        mvc.perform(get(RUTA + "/42"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("""
                        {"mensaje":"No se pudo completar la operación de áreas."}
                        """, JsonCompareMode.STRICT));
        assertThat(salida.getAll()).contains("ERROR", "Error inesperado al gestionar áreas",
                "DataIntegrityViolationException", "Detalle privado del controlador JDBC");
    }

    @Test
    void trataUnaReconstruccionInvalidaComoErrorInterno(CapturedOutput salida) throws Exception {
        when(areas.consultar(42L)).thenAnswer(invocacion ->
                Area.reconstruir(42L, "BOD-01", "Bodega", null, 42L, true));

        mvc.perform(get(RUTA + "/42"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("""
                        {"mensaje":"No se pudo completar la operación de áreas."}
                        """, JsonCompareMode.STRICT));

        assertThat(salida.getAll()).contains("Error inesperado al gestionar áreas",
                "IllegalArgumentException", "Un área no puede ser su propia área padre");
    }

    @TestComponent
    @RestController
    static class ControladorDePrueba extends AreasController {

        ControladorDePrueba(GestionarAreas areas) {
            super(areas);
        }
    }
}
