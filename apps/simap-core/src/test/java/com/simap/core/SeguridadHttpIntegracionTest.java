package com.simap.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.usuarios.application.AutenticarUsuario;
import com.simap.core.usuarios.application.GeneradorHashContrasena;
import com.simap.core.usuarios.application.RepositorioIdentidadesAutenticacion;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.BearerTokenErrors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@ExtendWith(OutputCaptureExtension.class)
@Import(SeguridadHttpIntegracionTest.DecodificadorConFallo.class)
class SeguridadHttpIntegracionTest extends SoportePostgresTest {

    private static final String LOGIN = "/api/auth/login";
    private static final String MOTOR = "/api/v1/maquinas/MOT-HTTP";
    private static final String LECTURAS = MOTOR + "/lecturas";
    private static final String UMBRALES = MOTOR + "/umbrales";
    private static final String CLAVE_PRUEBA = "  e\u0301\t ";
    private static final String CORREO_ACTIVO = "activo-http@example.invalid";
    private static final String CORREO_FALLO = "fallo-http@example.invalid";
    private static final String TOKEN_FALLO = "token-ficticio-fallo-jose";
    private static final String TOKEN_SOLICITUD_INVALIDA = "token-ficticio-invalid-request";
    private static final String VER = "MAQUINA_VER";
    private static final String GESTIONAR = "MAQUINA_GESTIONAR";
    private static final String ROLES = "/api/v1/roles";
    private static final String ROL_GESTIONAR = "ROL_GESTIONAR";
    private static final String AREA_GESTIONAR = "AREA_GESTIONAR";

    private final List<Long> usuariosPrueba = new ArrayList<>();
    private final List<Long> rolesPrueba = new ArrayList<>();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private GeneradorHashContrasena generador;
    @Autowired
    private JwtEncoder codificador;
    @Autowired
    private JwtDecoder decodificador;
    @MockitoSpyBean
    private Clock relojAplicacion;
    @Autowired
    private WebApplicationContext contextoWeb;
    @Autowired
    private PlatformTransactionManager gestorTransacciones;

    @MockitoSpyBean
    private RepositorioIdentidadesAutenticacion repositorio;

    @MockitoSpyBean
    private AutenticarUsuario casoDeUso;

    @AfterEach
    void eliminarDatosPropios() {
        jdbc.update("DELETE FROM usuario WHERE id = ANY (?)", new SqlArrayValue("bigint", usuariosPrueba.toArray()));
        jdbc.update("DELETE FROM rol WHERE id = ANY (?)", new SqlArrayValue("bigint", rolesPrueba.toArray()));
    }

    @Test
    void iniciaSesionConLaClaveLiteralYEmiteExactamenteLosPermisosPersistidos() throws Exception {
        long rol = crearRol("LECTOR", true, VER, "ANOMALIA_REPORTAR");
        long usuario = crearUsuario(CORREO_ACTIVO, rol, true, true, generador.generar(CLAVE_PRUEBA));

        var respuesta = mvc.perform(login("ACTIVO-HTTP@Example.Invalid", CLAVE_PRUEBA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer credencial-anterior-malformada"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$.tipoToken").value("Bearer"))
                .andExpect(resultado -> assertNull(resultado.getRequest().getSession(false)))
                .andReturn().getResponse();
        var cuerpo = mapper.readTree(respuesta.getContentAsString());
        assertThat(cuerpo.properties()).extracting(Map.Entry::getKey)
                .containsExactlyInAnyOrder("token", "tipoToken", "expiraEn");
        String token = cuerpo.path("token").textValue();
        var jwt = decodificador.decode(token);
        assertThat(jwt.getSubject()).isEqualTo(Long.toString(usuario));
        assertThat(jwt.getClaimAsStringList("permisos")).containsExactlyInAnyOrder(VER, "ANOMALIA_REPORTAR");
        assertThat(Instant.parse(cuerpo.path("expiraEn").textValue())).isEqualTo(jwt.getExpiresAt());

        mvc.perform(get(LECTURAS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound());
        mvc.perform(put(UMBRALES).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void todosLosRechazosDeCredencialesTienenElMismoEstadoYCuerpo(CapturedOutput salida) throws Exception {
        String hash = generador.generar(CLAVE_PRUEBA);
        long activo = crearRol("ACTIVO", true, VER);
        long inactivo = crearRol("INACTIVO", false, VER);
        crearUsuario(CORREO_ACTIVO, activo, true, true, hash);
        crearUsuario("pendiente-http@example.invalid", activo, false, false, null);
        crearUsuario("desactivado-http@example.invalid", activo, false, true, hash);
        crearUsuario("rol-inactivo-http@example.invalid", inactivo, true, true, hash);
        crearUsuario("ambiguo-http@example.invalid", activo, true, true, hash);
        crearUsuario("Ambiguo-HTTP@example.invalid", activo, false, false, null);

        String rechazo = comprobarRechazo(login(CORREO_ACTIVO, "contraseña distinta"));
        for (String correo : List.of("inexistente-http@example.invalid", "pendiente-http@example.invalid",
                "desactivado-http@example.invalid", "rol-inactivo-http@example.invalid", "ambiguo-http@example.invalid")) {
            assertThat(comprobarRechazo(login(correo, CLAVE_PRUEBA))).isEqualTo(rechazo);
        }
        assertThat(salida.getAll()).doesNotContain("Fallo operativo al procesar el inicio de sesión");
    }

    @Test
    void aceptaUnJsonValidoDeExactamente4096Bytes() throws Exception {
        comprobarRechazo(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(cuerpoDeTamano(4096)));

        verify(casoDeUso).autenticar(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rechazaUnCuerpoExcesivoConLongitudAusenteOIncorrecta(boolean longitudDeclarada) throws Exception {
        var solicitud = post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(cuerpoDeTamano(4097));
        if (longitudDeclarada) {
            solicitud.header(HttpHeaders.CONTENT_LENGTH, "16");
        }
        mvc.perform(solicitud.with(original -> {
                    var recibida = spy(original);
                    int longitud = longitudDeclarada ? 16 : -1;
                    doReturn(longitud).when(recibida).getContentLength();
                    doReturn((long) longitud).when(recibida).getContentLengthLong();
                    return recibida;
                }))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().json("""
                        {"mensaje":"El cuerpo de la solicitud supera el tamaño permitido"}
                        """, JsonCompareMode.STRICT));

        verifyNoInteractions(casoDeUso);
    }

    private static byte[] cuerpoDeTamano(int bytes) {
        String json = """
                {"correo":"ausenté-http@example.invalid","contrasena":"x"}
                """;
        return (json + " ".repeat(bytes - json.getBytes(StandardCharsets.UTF_8).length))
                .getBytes(StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "{", "{\"correo\":\"x\"}",
            "{\"correo\":42,\"contrasena\":\"detalle-ficticio\"}",
            "{\"correo\":\"x\",\"contrasena\":true}",
            "{\"correo\":\"x\",\"contrasena\":null}",
            "{\"correo\":\"x\",\"correo\":\"y\",\"contrasena\":\"x\"}",
            "{\"correo\":\"x\",\"contrasena\":\"x\"} {}"})
    void rechazaJsonMalformadoOIncompatibleSinReflejarLaEntrada(String cuerpo) throws Exception {
        mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().json("""
                        {"mensaje":"Se requiere un objeto JSON con correo y contrasena de tipo texto"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void devuelveUnErrorOperativoSanitizadoSiFallaLaConsultaDelLogin(CapturedOutput salida) throws Exception {
        doThrow(new IllegalStateException("detalle ficticio JDBC", new IllegalArgumentException("causa ficticia")))
                .when(repositorio).buscarPorCorreoNormalizado(CORREO_FALLO);

        mvc.perform(login(CORREO_FALLO, CLAVE_PRUEBA))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(content().json("""
                        {"mensaje":"No se pudo iniciar sesión"}
                        """, JsonCompareMode.STRICT));
        assertThat(salida.getAll()).contains("Fallo operativo al procesar el inicio de sesión")
                .doesNotContain(CORREO_FALLO, CLAVE_PRUEBA, "detalle ficticio JDBC", "causa ficticia");
    }

    @Test
    void conservaNoStoreSiElTipoDeContenidoNoEsJson() throws Exception {
        mvc.perform(post(LOGIN).contentType(MediaType.TEXT_PLAIN).content("entrada ficticia"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
    }

    @Test
    void noHabilitaUnPreflightParaUnOrigenSinConfigurar() throws Exception {
        mvc.perform(options(LOGIN).header(HttpHeaders.ORIGIN, "https://frontend.example.invalid")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void devuelve500EnUnFalloOperativoDelDecodificadorBearer(CapturedOutput salida) throws Exception {
        mvc.perform(get(LECTURAS).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN_FALLO))
                .andExpect(status().isInternalServerError())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(content().json("""
                        {"mensaje":"No se pudo validar la autenticación"}
                        """, JsonCompareMode.STRICT));
        assertThat(salida.getAll()).contains("Fallo operativo al validar la autenticación Bearer")
                .doesNotContain(TOKEN_FALLO, "detalle ficticio JOSE", "causa ficticia");
    }

    @Test
    void conservaInvalidRequestYElEstado400SinLaDescripcionOriginal() throws Exception {
        mvc.perform(get(LECTURAS).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN_SOLICITUD_INVALIDA))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("error=\"invalid_request\"")))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, not(containsString("detalle ficticio Bearer"))));
    }

    @Test
    void conservaInvalidTokenYElEstado401SinLaDescripcionDelResolvedor() throws Exception {
        mvc.perform(get(LECTURAS).header(HttpHeaders.AUTHORIZATION, "Bearer token con espacios"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("error=\"invalid_token\"")))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, not(containsString("Bearer token is malformed"))));
    }

    @Test
    void exigeBearerYDevuelve401ParaTokenInvalidoOExpirado() throws Exception {
        mvc.perform(get(LECTURAS))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));

        Instant vencimiento = relojAplicacion.instant().truncatedTo(ChronoUnit.SECONDS);
        var claims = JwtClaimsSet.builder().subject("42").issuer("simap-core").audience(List.of("simap-api"))
                .issuedAt(vencimiento.minusSeconds(60)).expiresAt(vencimiento).claim("permisos", List.of(VER)).build();
        var expirado = codificador.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        for (String token : List.of("token-malformado", expirado.getTokenValue())) {
            mvc.perform(get(LECTURAS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("error=\"invalid_token\"")))
                    .andExpect(jsonPath("$.mensaje").value("Autenticación requerida"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/lecturas", "/lecturas/actual", "/lecturas/stream", "/umbrales"})
    void protegeCadaConsultaDeMotorConElCodigoExacto(String ruta) throws Exception {
        mvc.perform(get(MOTOR + ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(MOTOR + ruta).with(tokenConPermisos(GESTIONAR, "ROLE_" + VER, "SCOPE_" + VER)))
                .andExpect(status().isForbidden())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("error=\"insufficient_scope\"")));
        mvc.perform(get(MOTOR + ruta).with(tokenConPermisos(VER))).andExpect(status().isNotFound());
    }

    @Test
    void exigeGestionarParaModificarUmbralesYDeniegaElRestoDeMetodosYRutas() throws Exception {
        mvc.perform(put(UMBRALES).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(UMBRALES).with(tokenConPermisos(VER)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(UMBRALES).with(tokenConPermisos(GESTIONAR)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"temperaturaAlertaC\":70}"))
                .andExpect(status().isNotFound());
        mvc.perform(post(LECTURAS).with(tokenConPermisos(VER, GESTIONAR))).andExpect(status().isForbidden());
        mvc.perform(get(LOGIN).with(tokenConPermisos(VER))).andExpect(status().isForbidden());
        mvc.perform(get("/logout").with(tokenConPermisos(VER))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/roles/1/usuarios").with(tokenConPermisos("ROL_GESTIONAR")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/permisos").with(tokenConPermisos("ROL_GESTIONAR")))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @Transactional(isolation = Isolation.READ_COMMITTED)
    void autorizaLaEdicionDeRolesAntesDeProcesarElJsonYElIdentificador(boolean jsonMalformado) throws Exception {
        long rol = crearRol("PRECEDENCIA", true, VER);
        String detalle = "/api/v1/roles/" + rol;
        String cambio = """
                {"nombre":"Renombrado","descripcion":"Cambio","activo":false,"permisos":["AREA_GESTIONAR"]}
                """;
        String rutaInvalida = jsonMalformado ? detalle : "/api/v1/roles/no-numerico";
        String cuerpoInvalido = jsonMalformado ? "{" : cambio;
        comprobarPrecedencia(() -> json(put(rutaInvalida), cuerpoInvalido), "ROL_GESTIONAR");
        comprobarDenegada(json(put(detalle), cambio));

        assertThat(jdbc.queryForMap("SELECT nombre, descripcion, activo FROM rol WHERE id = ?", rol))
                .containsEntry("nombre", "HTTP_PRUEBA_PRECEDENCIA")
                .containsEntry("descripcion", "Rol de prueba HTTP").containsEntry("activo", true);
        assertThat(jdbc.queryForList("""
                SELECT p.codigo FROM rol_permiso rp JOIN permiso p ON p.id = rp.permiso_id WHERE rp.rol_id = ?
                """, String.class, rol)).containsExactly(VER);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @Transactional(isolation = Isolation.READ_COMMITTED)
    void autorizaElRenombradoDeAreasAntesDeProcesarElJsonYElIdentificador(boolean jsonMalformado) throws Exception {
        long area = crearAreaPrecedencia();
        String detalle = "/api/v1/areas/" + area;
        String cambio = "{\"nombre\":\"Área renombrada\"}";
        String rutaInvalida = jsonMalformado ? detalle : "/api/v1/areas/no-numerico";
        String cuerpoInvalido = jsonMalformado ? "{" : cambio;
        comprobarPrecedencia(() -> json(patch(rutaInvalida), cuerpoInvalido), "AREA_GESTIONAR");
        comprobarDenegada(json(patch(detalle), cambio));

        assertThat(jdbc.queryForMap("SELECT nombre, activo FROM area WHERE id = ?", area))
                .containsEntry("nombre", "Área de precedencia HTTP").containsEntry("activo", true);
    }

    @Test
    @Transactional(isolation = Isolation.READ_COMMITTED)
    void autorizaLaEdicionDeUmbralesAntesDeProcesarElJson() throws Exception {
        long area = crearAreaPrecedencia();
        jdbc.update("""
                INSERT INTO maquina (area_id, tipo_maquina_id, codigo_interno, nombre, umbral_temp_alerta_c)
                SELECT ?, id, 'MOT-HTTP', 'Motor de precedencia HTTP', 60
                FROM tipo_maquina WHERE codigo = 'MOTOR_ELECTRICO'
                """, area);
        comprobarPrecedencia(() -> json(put(UMBRALES), "{"), GESTIONAR);
        comprobarDenegada(json(put(UMBRALES), "{\"temperaturaAlertaC\":70}"));

        assertThat(jdbc.queryForObject(
                "SELECT umbral_temp_alerta_c FROM maquina WHERE codigo_interno = 'MOT-HTTP'", BigDecimal.class))
                .isEqualByComparingTo("60");
    }

    private void comprobarPrecedencia(Supplier<MockHttpServletRequestBuilder> solicitud, String permiso)
            throws Exception {
        mvc.perform(solicitud.get()).andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        mvc.perform(solicitud.get().header(HttpHeaders.AUTHORIZATION, "Bearer token-malformado"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("invalid_token")));
        comprobarDenegada(solicitud.get());
        mvc.perform(solicitud.get().with(tokenConPermisos(permiso))).andExpect(status().isBadRequest());
    }

    private void comprobarDenegada(MockHttpServletRequestBuilder solicitud) throws Exception {
        mvc.perform(solicitud.with(tokenConPermisos(VER))).andExpect(status().isForbidden())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("insufficient_scope")))
                .andExpect(jsonPath("$.mensaje").value("Permisos insuficientes"));
    }

    private long crearAreaPrecedencia() {
        return jdbc.queryForObject("""
                INSERT INTO area (codigo, nombre) VALUES ('AREA-PRECEDENCIA-HTTP', 'Área de precedencia HTTP')
                RETURNING id
                """, Long.class);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder solicitud, String cuerpo) {
        return solicitud.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    void unRolPersonalizadoPuedeGestionarRolesConElPermisoEmitidoEnElLogin() throws Exception {
        long rol = crearRol("COORDINADOR_DE_TURNO", true, "ROL_GESTIONAR");
        crearUsuario(CORREO_ACTIVO, rol, true, true, generador.generar(CLAVE_PRUEBA));
        String bearer = "Bearer " + tokenDeLogin();

        mvc.perform(get("/api/v1/roles").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/permisos").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/areas").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden());
    }

    @Test
    void conservaElPermisoDelJwtAnteriorHastaExpirarYElNuevoReflejaElCambio() throws Exception {
        long rol = crearRol("GESTOR_TEMPORAL", true, ROL_GESTIONAR, VER);
        long usuario = crearUsuario(CORREO_ACTIVO, rol, true, true, generador.generar(CLAVE_PRUEBA));
        String anterior = tokenDeLogin();
        var jwtAnterior = decodificador.decode(anterior);
        assertThat(jwtAnterior.getClaimAsStringList("permisos")).containsExactlyInAnyOrder(ROL_GESTIONAR, VER);
        String detalle = ROLES + "/" + rol;
        String cambio = """
                {"nombre":"Gestor temporal","descripcion":"Permiso retirado","activo":true,"permisos":["MAQUINA_VER"]}
                """;

        var transaccion = new TransactionTemplate(gestorTransacciones);
        transaccion.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaccion.executeWithoutResult(estado -> {
            jdbc.update("UPDATE usuario SET activo = false WHERE id <> ? AND activo", usuario);
            assertDoesNotThrow(() -> mvc.perform(json(put(detalle), cambio)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + anterior))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString(ROL_GESTIONAR))));
            estado.setRollbackOnly();
        });
        mvc.perform(get(detalle).header(HttpHeaders.AUTHORIZATION, "Bearer " + anterior))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permisos", hasItem(ROL_GESTIONAR)));

        mvc.perform(json(put(detalle), cambio).header(HttpHeaders.AUTHORIZATION, "Bearer " + anterior))
                .andExpect(status().isOk()).andExpect(jsonPath("$.permisos[0]").value(VER));

        String nuevo = tokenDeLogin();
        assertThat(decodificador.decode(nuevo).getClaimAsStringList("permisos")).containsExactly(VER);
        mvc.perform(json(put(detalle), cambio).header(HttpHeaders.AUTHORIZATION, "Bearer " + nuevo))
                .andExpect(status().isForbidden());
        mvc.perform(json(put(detalle), cambio.replace("Permiso retirado", "Cambio con JWT anterior"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + anterior))
                .andExpect(status().isOk()).andExpect(jsonPath("$.descripcion").value("Cambio con JWT anterior"));

        doReturn(jwtAnterior.getExpiresAt()).when(relojAplicacion).instant();
        mvc.perform(get(detalle).header(HttpHeaders.AUTHORIZATION, "Bearer " + anterior))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("invalid_token")));
    }

    @ParameterizedTest(name = "{0} {1} exige {2} por método")
    @MethodSource("operacionesProtegidas")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    void compruebaLaAutorizacionPorMetodoSinFiltros(HttpMethod metodo, String ruta, String permiso, String cuerpo) {
        var mvcSinFiltros = MockMvcBuilders.webAppContextSetup(contextoWeb).build();
        var autoridades = Stream.of(VER, GESTIONAR, ROL_GESTIONAR, AREA_GESTIONAR)
                .filter(codigo -> !codigo.equals(permiso)).map(SimpleGrantedAuthority::new).toList();
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated("42", null, autoridades));
        SecurityContextHolder.setContext(contexto);
        try {
            var solicitud = request(metodo, ruta);
            if (cuerpo != null) {
                json(solicitud, cuerpo);
            }
            assertThatThrownBy(() -> mvcSinFiltros.perform(solicitud))
                    .isInstanceOf(ServletException.class)
                    .hasRootCauseInstanceOf(AccessDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static Stream<Arguments> operacionesProtegidas() {
        String detalle = ROLES + "/1";
        String altaRol = "{\"nombre\":\"Rol de prueba\",\"descripcion\":\"\",\"permisos\":[\"MAQUINA_VER\"]}";
        String edicionRol = "{\"nombre\":\"Rol de prueba\",\"descripcion\":\"\","
                + "\"activo\":true,\"permisos\":[\"MAQUINA_VER\"]}";
        String areas = "/api/v1/areas";
        String area = areas + "/1";
        return Stream.of(
                Arguments.of(HttpMethod.GET, ROLES, ROL_GESTIONAR, null),
                Arguments.of(HttpMethod.GET, detalle, ROL_GESTIONAR, null),
                Arguments.of(HttpMethod.GET, "/api/v1/permisos", ROL_GESTIONAR, null),
                Arguments.of(HttpMethod.POST, ROLES, ROL_GESTIONAR, altaRol),
                Arguments.of(HttpMethod.PUT, detalle, ROL_GESTIONAR, edicionRol),
                Arguments.of(HttpMethod.DELETE, detalle, ROL_GESTIONAR, null),
                Arguments.of(HttpMethod.GET, areas, AREA_GESTIONAR, null),
                Arguments.of(HttpMethod.GET, area, AREA_GESTIONAR, null),
                Arguments.of(HttpMethod.POST, areas, AREA_GESTIONAR, "{\"codigo\":\"PRUEBA\",\"nombre\":\"Prueba\"}"),
                Arguments.of(HttpMethod.PATCH, area, AREA_GESTIONAR, "{\"nombre\":\"Prueba\"}"),
                Arguments.of(HttpMethod.PATCH, area + "/desactivar", AREA_GESTIONAR, null),
                Arguments.of(HttpMethod.GET, LECTURAS, VER, null),
                Arguments.of(HttpMethod.GET, LECTURAS + "/actual", VER, null),
                Arguments.of(HttpMethod.GET, LECTURAS + "/stream", VER, null),
                Arguments.of(HttpMethod.GET, UMBRALES, VER, null),
                Arguments.of(HttpMethod.PUT, UMBRALES, GESTIONAR, "{\"temperaturaAlertaC\":70}"),
                Arguments.of(HttpMethod.GET, "/api/v1/lecturas/recientes", VER, null),
                Arguments.of(HttpMethod.GET, "/api/v1/referencia/maquinas/MOT-01/requisito-manual", VER, null));
    }

    @Test
    void protegeLosDosEjemplosDeDesarrolloConMaquinaVer() throws Exception {
        for (String ruta : List.of("/api/v1/lecturas/recientes",
                "/api/v1/referencia/maquinas/MOT-01/requisito-manual")) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
            mvc.perform(get(ruta).with(tokenConPermisos(GESTIONAR))).andExpect(status().isForbidden());
            mvc.perform(get(ruta).with(tokenConPermisos(VER))).andExpect(status().isOk());
        }
    }

    @Test
    void permiteSoloElDespachoDeErrorInternoYConservaLaProteccionEnAsync() throws Exception {
        mvc.perform(get("/error")).andExpect(status().isUnauthorized());
        mvc.perform(get("/error").with(tokenConPermisos(VER))).andExpect(status().isForbidden());
        mvc.perform(get("/error").with(solicitud -> {
            solicitud.setDispatcherType(DispatcherType.ERROR);
            solicitud.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 400);
            return solicitud;
        })).andExpect(status().isBadRequest());
        for (DispatcherType despacho : List.of(DispatcherType.ERROR, DispatcherType.ASYNC)) {
            mvc.perform(get(LECTURAS).with(solicitud -> {
                solicitud.setDispatcherType(despacho);
                return solicitud;
            })).andExpect(status().isUnauthorized());
        }
    }

    private String tokenDeLogin() throws Exception {
        var respuesta = mvc.perform(login(CORREO_ACTIVO, CLAVE_PRUEBA)).andExpect(status().isOk())
                .andReturn().getResponse();
        return mapper.readTree(respuesta.getContentAsString()).path("token").textValue();
    }

    private MockHttpServletRequestBuilder login(String correo, String contrasena) throws Exception {
        return post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("correo", correo, "contrasena", contrasena)));
    }

    private String comprobarRechazo(MockHttpServletRequestBuilder intento) throws Exception {
        return mvc.perform(intento)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().json("""
                        {"mensaje":"Correo o contraseña incorrectos"}
                        """, JsonCompareMode.STRICT))
                .andReturn().getResponse().getContentAsString();
    }

    private long crearRol(String nombre, boolean activo, String... permisos) {
        long id = jdbc.queryForObject("""
                INSERT INTO rol (nombre, descripcion, activo) VALUES (?, 'Rol de prueba HTTP', ?) RETURNING id
                """, Long.class, "HTTP_PRUEBA_" + nombre, activo);
        rolesPrueba.add(id);
        for (String codigo : permisos) {
            jdbc.update("INSERT INTO rol_permiso SELECT ?, id FROM permiso WHERE codigo = ?", id, codigo);
        }
        return id;
    }

    private long crearUsuario(String correo, long rol, boolean activo, boolean activado, String hash) {
        long id = jdbc.queryForObject("""
                INSERT INTO usuario (rol_id, nombre_completo, correo, activo, activado_en, contrasena_hash)
                VALUES (?, 'Usuario de prueba HTTP', ?, ?, CASE WHEN ? THEN CURRENT_TIMESTAMP END, ?) RETURNING id
                """, Long.class, rol, correo, activo, activado, hash);
        usuariosPrueba.add(id);
        return id;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DecodificadorConFallo {

        @Bean
        @Primary
        JwtDecoder decodificadorHttpPrueba(@Qualifier("decodificadorJwt") JwtDecoder real) {
            return token -> {
                if (TOKEN_FALLO.equals(token)) {
                    throw new JwtException("detalle ficticio JOSE", new IllegalStateException("causa ficticia"));
                }
                if (TOKEN_SOLICITUD_INVALIDA.equals(token)) {
                    throw new OAuth2AuthenticationException(BearerTokenErrors.invalidRequest("detalle ficticio Bearer"));
                }
                return real.decode(token);
            };
        }
    }
}
