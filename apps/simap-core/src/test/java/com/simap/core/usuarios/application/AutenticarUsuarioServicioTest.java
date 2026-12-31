package com.simap.core.usuarios.application;

import com.simap.core.usuarios.application.AutenticarUsuario.Credenciales;
import com.simap.core.usuarios.application.AutenticarUsuario.TokenAcceso;
import com.simap.core.usuarios.application.RepositorioIdentidadesAutenticacion.Resultado;
import com.simap.core.usuarios.domain.IdentidadAutenticable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AutenticarUsuarioServicioTest {

    private static final long USUARIO_ID = 42;
    private static final String CORREO = "i@example.org";
    private static final String CONTRASENA_FICTICIA = "  a\u0301\t ";
    private static final String HASH_FICTICIO = "hash-ficticio";
    private static final String TOKEN_FICTICIO = "token-ficticio";
    private static final Set<String> PERMISOS = Set.of("MAQUINA_VER", "ANOMALIA_REPORTAR");
    private static final Instant EXPIRACION = Instant.parse("2027-01-01T00:00:00Z");
    private static final Credenciales CREDENCIALES = new Credenciales("I@EXAMPLE.ORG", CONTRASENA_FICTICIA);

    private final RepositorioIdentidadesAutenticacion repositorio = mock(RepositorioIdentidadesAutenticacion.class);
    private final VerificadorContrasena verificador = mock(VerificadorContrasena.class);
    private final EmisorTokenAcceso emisor = mock(EmisorTokenAcceso.class);
    private final AutenticarUsuario servicio = new AutenticarUsuarioServicio(repositorio, verificador, emisor);

    @Test
    void autenticaConCorreoNormalizadoYContrasenaLiteralYDevuelveElTokenConSuExpiracion() {
        when(repositorio.buscarPorCorreoNormalizado(CORREO)).thenReturn(identidad(true, true, HASH_FICTICIO));
        when(verificador.verificar(CONTRASENA_FICTICIA, HASH_FICTICIO)).thenReturn(true);
        var token = new TokenAcceso(TOKEN_FICTICIO, EXPIRACION);
        when(emisor.emitir(USUARIO_ID, PERMISOS)).thenReturn(token);

        assertEquals(Optional.of(token), servicio.autenticar(CREDENCIALES));

        verify(emisor).emitir(USUARIO_ID, PERMISOS);
    }

    @Test
    void rechazaUnaContrasenaIncorrectaSinEmitirToken() {
        comprobarRechazo(identidad(true, true, HASH_FICTICIO), HASH_FICTICIO, false);
    }

    @Test
    void verificaLaContrasenaCuandoElCorreoNoExiste() {
        comprobarRechazo(new Resultado.Inexistente(), null, false);
    }

    @Test
    void verificaLaContrasenaSinTomarElHashDeNingunaCuentaCuandoLaIdentidadEsAmbigua() {
        comprobarRechazo(new Resultado.Ambigua(), null, false);
    }

    @Test
    void rechazaAUnUsuarioPendienteAunqueSuRolEsteActivo() {
        comprobarRechazo(identidad(false, true, null), null, false);
    }

    @Test
    void rechazaAUnUsuarioDesactivadoAunqueLaContrasenaCoincida() {
        comprobarRechazo(identidad(false, true, HASH_FICTICIO), HASH_FICTICIO, true);
    }

    @Test
    void rechazaUnRolInactivoAunqueElUsuarioEsteActivoYLaContrasenaCoincida() {
        comprobarRechazo(identidad(true, false, HASH_FICTICIO), HASH_FICTICIO, true);
    }

    @ParameterizedTest
    @MethodSource("hashesNoUtilizables")
    void verificaYRechazaUnaCuentaActivaConUnHashAusenteONoUtilizable(String hash) {
        comprobarRechazo(identidad(true, true, hash), hash, false);
    }

    static Stream<String> hashesNoUtilizables() {
        return Stream.of(null, "", " ", "hash-no-compatible");
    }

    @ParameterizedTest
    @NullAndEmptySource
    void verificaYRechazaSiLaContrasenaEstaAusenteOVacia(String contrasena) {
        when(repositorio.buscarPorCorreoNormalizado(CORREO)).thenReturn(identidad(true, true, HASH_FICTICIO));
        when(verificador.verificar(contrasena, HASH_FICTICIO)).thenReturn(false);

        assertEquals(Optional.empty(), servicio.autenticar(new Credenciales(CORREO, contrasena)));

        verify(verificador).verificar(contrasena, HASH_FICTICIO);
        verifyNoInteractions(emisor);
    }

    @Test
    void propagaElFalloOperativoDeConsulta() {
        var fallo = new IllegalStateException("No se pudo consultar la identidad");
        when(repositorio.buscarPorCorreoNormalizado(CORREO)).thenThrow(fallo);

        assertSame(fallo, assertThrows(IllegalStateException.class, () -> servicio.autenticar(CREDENCIALES)));
        verifyNoInteractions(emisor);
    }

    @Test
    void propagaElFalloOperativoDeVerificacion() {
        var fallo = new IllegalStateException("No se pudo verificar la credencial");
        when(repositorio.buscarPorCorreoNormalizado(CORREO)).thenReturn(identidad(true, true, HASH_FICTICIO));
        when(verificador.verificar(CONTRASENA_FICTICIA, HASH_FICTICIO)).thenThrow(fallo);

        assertSame(fallo, assertThrows(IllegalStateException.class, () -> servicio.autenticar(CREDENCIALES)));
        verifyNoInteractions(emisor);
    }

    @Test
    void propagaElFalloOperativoDeEmision() {
        var fallo = new IllegalStateException("No se pudo emitir el token");
        when(repositorio.buscarPorCorreoNormalizado(CORREO)).thenReturn(identidad(true, true, HASH_FICTICIO));
        when(verificador.verificar(CONTRASENA_FICTICIA, HASH_FICTICIO)).thenReturn(true);
        when(emisor.emitir(USUARIO_ID, PERMISOS)).thenThrow(fallo);

        assertSame(fallo, assertThrows(IllegalStateException.class, () -> servicio.autenticar(CREDENCIALES)));
    }

    @Test
    void lasRepresentacionesDeTextoOmitenLaContrasenaElHashYElToken() {
        assertFalse(CREDENCIALES.toString().contains(CONTRASENA_FICTICIA));
        assertFalse(identidad(true, true, HASH_FICTICIO).toString().contains(HASH_FICTICIO));
        assertFalse(new TokenAcceso(TOKEN_FICTICIO, EXPIRACION).toString().contains(TOKEN_FICTICIO));
    }

    private void comprobarRechazo(Resultado resultado, String hash, boolean coincide) {
        when(repositorio.buscarPorCorreoNormalizado(CORREO)).thenReturn(resultado);
        when(verificador.verificar(CONTRASENA_FICTICIA, hash)).thenReturn(coincide);

        assertEquals(Optional.empty(), servicio.autenticar(CREDENCIALES));

        verify(verificador).verificar(CONTRASENA_FICTICIA, hash);
        verifyNoInteractions(emisor);
    }

    private static Resultado.Unica identidad(boolean usuarioActivo, boolean rolActivo, String hash) {
        return new Resultado.Unica(new IdentidadAutenticable(USUARIO_ID, usuarioActivo, rolActivo, hash, PERMISOS));
    }
}
