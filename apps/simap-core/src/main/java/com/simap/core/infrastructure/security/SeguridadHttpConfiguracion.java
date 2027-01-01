package com.simap.core.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.BearerTokenErrorCodes;
import org.springframework.security.oauth2.server.resource.BearerTokenErrors;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.DispatcherTypeRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableWebSecurity
@EnableMethodSecurity
class SeguridadHttpConfiguracion {

    private static final Logger LOG = LoggerFactory.getLogger(SeguridadHttpConfiguracion.class);
    private static final String MAQUINA_VER = "MAQUINA_VER";
    private static final String MAQUINA_GESTIONAR = "MAQUINA_GESTIONAR";
    private static final String AREA_GESTIONAR = "AREA_GESTIONAR";
    private static final String ROL_GESTIONAR = "ROL_GESTIONAR";
    private static final String MAQUINAS = "/api/v1/maquinas/{codigoInterno}";
    private static final String AREAS = "/api/v1/areas";
    private static final String ROLES = "/api/v1/roles";
    private static final String REFERENCIA = "/api/v1/referencia/maquinas/{codigo}/requisito-manual";
    private static final String DEMO = "/api/v1/lecturas/recientes";
    private static final String[] DOCUMENTACION = {
            "/swagger-ui", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml"
    };
    private static final PathPatternRequestMatcher.Builder RUTAS = PathPatternRequestMatcher.withDefaults();

    @Bean
    SecurityFilterChain seguridadHttp(HttpSecurity http, JwtDecoder decodificadorJwt, Environment entorno,
            ObjectMapper mapper) throws Exception {
        boolean desarrollo = entorno.acceptsProfiles(Profiles.of("dev & !prod"));
        RequestMatcher publicas = rutasPublicas(desarrollo);
        RequestMatcher noPublicadas = rutasNoPublicadas(desarrollo);
        var contextoSolicitud = new RequestAttributeSecurityContextRepository();
        var resolver = new DefaultBearerTokenResolver();
        var entrada = entradaBearer(noPublicadas, mapper);
        var denegado = accesoDenegado(noPublicadas, mapper);
        var errorInterno = new AndRequestMatcher(new DispatcherTypeRequestMatcher(DispatcherType.ERROR),
                RUTAS.matcher("/error"));

        return http
                // La API obtiene la credencial del encabezado Authorization, sin cookies de autenticación.
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .securityContext(contexto -> contexto.securityContextRepository(contextoSolicitud))
                .authorizeHttpRequests(reglas -> {
                    // La cadena comprueba permisos antes de que MVC resuelva los argumentos del controlador.
                    reglas.requestMatchers(errorInterno, publicas).permitAll()
                            .requestMatchers(HttpMethod.GET, MAQUINAS + "/lecturas", MAQUINAS + "/lecturas/actual",
                                    MAQUINAS + "/lecturas/stream", MAQUINAS + "/umbrales").hasAuthority(MAQUINA_VER)
                            .requestMatchers(HttpMethod.PUT, MAQUINAS + "/umbrales").hasAuthority(MAQUINA_GESTIONAR)
                            .requestMatchers(HttpMethod.GET, AREAS, AREAS + "/{id}").hasAuthority(AREA_GESTIONAR)
                            .requestMatchers(HttpMethod.POST, AREAS).hasAuthority(AREA_GESTIONAR)
                            .requestMatchers(HttpMethod.PATCH, AREAS + "/{id}", AREAS + "/{id}/desactivar")
                                    .hasAuthority(AREA_GESTIONAR)
                            .requestMatchers(HttpMethod.GET, ROLES, ROLES + "/{id}", "/api/v1/permisos")
                                    .hasAuthority(ROL_GESTIONAR)
                            .requestMatchers(HttpMethod.POST, ROLES).hasAuthority(ROL_GESTIONAR)
                            .requestMatchers(HttpMethod.PUT, ROLES + "/{id}").hasAuthority(ROL_GESTIONAR)
                            .requestMatchers(HttpMethod.DELETE, ROLES + "/{id}").hasAuthority(ROL_GESTIONAR);
                    if (desarrollo) {
                        reglas.requestMatchers(HttpMethod.GET, REFERENCIA, DEMO).hasAuthority(MAQUINA_VER);
                    }
                    reglas.anyRequest().denyAll();
                })
                .exceptionHandling(errores -> errores.authenticationEntryPoint(entrada).accessDeniedHandler(denegado))
                .oauth2ResourceServer(bearer -> bearer
                        .bearerTokenResolver(solicitud -> publicas.matches(solicitud) || noPublicadas.matches(solicitud)
                                ? null : resolver.resolve(solicitud))
                        .authenticationEntryPoint(entrada)
                        .accessDeniedHandler(denegado)
                        .jwt(jwt -> jwt.decoder(decodificadorJwt).jwtAuthenticationConverter(convertidorJwt()))
                        .withObjectPostProcessor(new ObjectPostProcessor<BearerTokenAuthenticationFilter>() {
                            @Override
                            public <O extends BearerTokenAuthenticationFilter> O postProcess(O filtro) {
                                // Conserva el contexto en redispatch ASYNC y envía los fallos al manejador HTTP.
                                filtro.setSecurityContextRepository(contextoSolicitud);
                                filtro.setAuthenticationFailureHandler(entrada::commence);
                                return filtro;
                            }
                        }))
                .build();
    }

    @Bean
    OpenAPI contratoApi() {
        return new OpenAPI()
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }

    private static RequestMatcher rutasPublicas(boolean desarrollo) {
        return new OrRequestMatcher(RUTAS.matcher(HttpMethod.POST, "/api/auth/login"),
                RUTAS.matcher(HttpMethod.GET, "/actuator/health"),
                desarrollo ? rutasGet(DOCUMENTACION) : solicitud -> false);
    }

    private static RequestMatcher rutasNoPublicadas(boolean desarrollo) {
        var actuatorEnv = RUTAS.matcher(HttpMethod.GET, "/actuator/env");
        if (desarrollo) {
            return actuatorEnv;
        }
        // Conserva el 404 de las rutas deshabilitadas, sin abrirlas en la cadena de seguridad.
        return new OrRequestMatcher(actuatorEnv, rutasGet(DOCUMENTACION),
                rutasGet(REFERENCIA, DEMO, "/webjars/swagger-ui/**"));
    }

    private static RequestMatcher rutasGet(String... patrones) {
        return new OrRequestMatcher(Arrays.stream(patrones)
                .<RequestMatcher>map(patron -> RUTAS.matcher(HttpMethod.GET, patron)).toList());
    }

    private static JwtAuthenticationConverter convertidorJwt() {
        var autoridades = new JwtGrantedAuthoritiesConverter();
        autoridades.setAuthoritiesClaimName("permisos");
        autoridades.setAuthorityPrefix("");
        var jwt = new JwtAuthenticationConverter();
        jwt.setPrincipalClaimName(JwtClaimNames.SUB);
        jwt.setJwtGrantedAuthoritiesConverter(autoridades);
        return jwt;
    }

    private static AuthenticationEntryPoint entradaBearer(RequestMatcher noPublicadas, ObjectMapper mapper) {
        var bearer = new BearerTokenAuthenticationEntryPoint();
        return (solicitud, respuesta, error) -> {
            if (noPublicadas.matches(solicitud)) {
                respuesta.setStatus(HttpServletResponse.SC_NOT_FOUND);
            } else if (error instanceof AuthenticationServiceException) {
                LOG.error("Fallo operativo al validar la autenticación Bearer");
                respuesta.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                escribirError(respuesta, mapper, "No se pudo validar la autenticación");
            } else {
                var rechazo = error instanceof OAuth2AuthenticationException oauth
                        ? sanitizarRechazoBearer(oauth) : error;
                bearer.commence(solicitud, respuesta, rechazo);
                escribirError(respuesta, mapper, "Autenticación requerida");
            }
        };
    }

    private static OAuth2AuthenticationException sanitizarRechazoBearer(OAuth2AuthenticationException error) {
        var rechazo = BearerTokenErrorCodes.INVALID_REQUEST.equals(error.getError().getErrorCode())
                ? BearerTokenErrors.invalidRequest("Solicitud de autenticación inválida")
                : BearerTokenErrors.invalidToken("Token de acceso inválido");
        return new OAuth2AuthenticationException(rechazo);
    }

    private static AccessDeniedHandler accesoDenegado(RequestMatcher noPublicadas, ObjectMapper mapper) {
        var bearer = new BearerTokenAccessDeniedHandler();
        return (solicitud, respuesta, error) -> {
            if (noPublicadas.matches(solicitud)) {
                respuesta.setStatus(HttpServletResponse.SC_NOT_FOUND);
            } else {
                bearer.handle(solicitud, respuesta, error);
                escribirError(respuesta, mapper, "Permisos insuficientes");
            }
        };
    }

    private static void escribirError(HttpServletResponse respuesta, ObjectMapper mapper, String mensaje)
            throws IOException {
        respuesta.setCharacterEncoding(StandardCharsets.UTF_8.name());
        respuesta.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(respuesta.getOutputStream(), Map.of("mensaje", mensaje));
    }
}
