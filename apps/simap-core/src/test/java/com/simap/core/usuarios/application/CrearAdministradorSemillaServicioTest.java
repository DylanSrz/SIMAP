package com.simap.core.usuarios.application;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class CrearAdministradorSemillaServicioTest {

    private static final String NOMBRE = "María Pérez";
    private static final String CORREO = "maria@example.org";
    private static final String CONTRASENA_FICTICIA = "Aa1!" + "a".repeat(8);
    private static final String HASH_FICTICIO = "hash-de-prueba";

    private final RepositorioAdministradorSemilla repositorio = mock(RepositorioAdministradorSemilla.class);
    private final GeneradorHashContrasena generadorHash = mock(GeneradorHashContrasena.class);
    private final CrearAdministradorSemilla casoDeUso =
            new CrearAdministradorSemillaServicio(repositorio, generadorHash);

    @Test
    void generaElHashYSolicitaCrearUnAdministradorActivoCuandoNoExiste() {
        when(repositorio.existeAdministrador()).thenReturn(false);
        when(generadorHash.generar(CONTRASENA_FICTICIA)).thenReturn(HASH_FICTICIO);

        casoDeUso.crear(NOMBRE, "MarIA@EXAMPLE.Org", CONTRASENA_FICTICIA);

        // El orden confirma que se consulta primero y que la escritura recibe el hash ya generado.
        var orden = inOrder(repositorio, generadorHash);
        orden.verify(repositorio).existeAdministrador();
        orden.verify(generadorHash).generar(CONTRASENA_FICTICIA);
        orden.verify(repositorio).crearActivoSiNoExiste(NOMBRE, CORREO, HASH_FICTICIO);
        verifyNoMoreInteractions(repositorio, generadorHash);
    }

    @Test
    void conservaAlAdministradorExistenteAunqueSeRecibanCredencialesValidas() {
        when(repositorio.existeAdministrador()).thenReturn(true);

        casoDeUso.crear(NOMBRE, CORREO, CONTRASENA_FICTICIA);

        verificarQueSoloConsultoLaExistencia();
    }

    @Test
    void permiteArrancarSinCredencialesSiYaExisteUnAdministrador() {
        when(repositorio.existeAdministrador()).thenReturn(true);

        assertDoesNotThrow(() -> casoDeUso.crear(null, null, null));

        verificarQueSoloConsultoLaExistencia();
    }

    @Test
    void ignoraCredencialesInvalidasSiYaExisteUnAdministrador() {
        when(repositorio.existeAdministrador()).thenReturn(true);

        assertDoesNotThrow(() -> casoDeUso.crear(" ", "correo-invalido", "corta"));

        verificarQueSoloConsultoLaExistencia();
    }

    @Test
    void exigeLaContrasenaSiDebeCrearAlAdministrador() {
        when(repositorio.existeAdministrador()).thenReturn(false);

        var error = assertThrows(IllegalArgumentException.class, () -> casoDeUso.crear(NOMBRE, CORREO, null));

        assertEquals("Se requiere la contraseña del administrador semilla", error.getMessage());
        verificarQueSoloConsultoLaExistencia();
    }

    @Test
    void rechazaUnaContrasenaQueIncumpleLaComposicionSinExponerla() {
        when(repositorio.existeAdministrador()).thenReturn(false);
        String contrasenaInvalida = "abcdefghijkl1!";

        var error = assertThrows(IllegalArgumentException.class,
                () -> casoDeUso.crear(NOMBRE, CORREO, contrasenaInvalida));

        assertEquals("La contraseña debe incluir una mayúscula, una minúscula, un número y un carácter especial",
                error.getMessage());
        // El texto de la excepción puede acabar en un log de arranque.
        assertFalse(error.toString().contains(contrasenaInvalida));
        verificarQueSoloConsultoLaExistencia();
    }

    @ParameterizedTest
    @CsvSource({"'', maria@example.org", "María Pérez, correo-invalido"})
    void detieneLaCreacionSiElNombreOElCorreoSonInvalidos(String nombre, String correo) {
        when(repositorio.existeAdministrador()).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> casoDeUso.crear(nombre, correo, CONTRASENA_FICTICIA));

        verificarQueSoloConsultoLaExistencia();
    }

    @Test
    void rechazaElCorreoSiLaNormalizacionLoHaceSuperarElLimite() {
        when(repositorio.existeAdministrador()).thenReturn(false);
        // La I con punto se convierte en dos puntos de código al pasar a minúsculas.
        String correo = "a".repeat(137) + "İ@example.org";
        assertEquals(150, correo.codePointCount(0, correo.length()));

        var error = assertThrows(IllegalArgumentException.class,
                () -> casoDeUso.crear(NOMBRE, correo, CONTRASENA_FICTICIA));

        assertEquals("El correo no puede superar 150 caracteres", error.getMessage());
        verificarQueSoloConsultoLaExistencia();
    }

    @Test
    void propagaElErrorDeConsultaSinIntentarCrearAlAdministrador() {
        var fallo = new IllegalStateException("No se pudo consultar el rol administrador");
        when(repositorio.existeAdministrador()).thenThrow(fallo);

        // El arranque debe recibir el error del puerto para distinguirlo de una consulta exitosa.
        assertSame(fallo, assertThrows(IllegalStateException.class,
                () -> casoDeUso.crear(NOMBRE, CORREO, CONTRASENA_FICTICIA)));
        verificarQueSoloConsultoLaExistencia();
    }

    @Test
    void propagaElErrorDelGeneradorDeHashSinPersistir() {
        var fallo = new IllegalStateException("No se pudo generar el hash");
        when(repositorio.existeAdministrador()).thenReturn(false);
        when(generadorHash.generar(CONTRASENA_FICTICIA)).thenThrow(fallo);

        assertSame(fallo, assertThrows(IllegalStateException.class,
                () -> casoDeUso.crear(NOMBRE, CORREO, CONTRASENA_FICTICIA)));
        verify(repositorio).existeAdministrador();
        verify(generadorHash).generar(CONTRASENA_FICTICIA);
        verifyNoMoreInteractions(repositorio, generadorHash);
    }

    @Test
    void propagaElErrorDePersistencia() {
        var fallo = new IllegalStateException("No se pudo persistir al administrador semilla");
        when(repositorio.existeAdministrador()).thenReturn(false);
        when(generadorHash.generar(CONTRASENA_FICTICIA)).thenReturn(HASH_FICTICIO);
        doThrow(fallo).when(repositorio).crearActivoSiNoExiste(NOMBRE, CORREO, HASH_FICTICIO);

        assertSame(fallo, assertThrows(IllegalStateException.class,
                () -> casoDeUso.crear(NOMBRE, CORREO, CONTRASENA_FICTICIA)));

        var orden = inOrder(repositorio, generadorHash);
        orden.verify(repositorio).existeAdministrador();
        orden.verify(generadorHash).generar(CONTRASENA_FICTICIA);
        orden.verify(repositorio).crearActivoSiNoExiste(NOMBRE, CORREO, HASH_FICTICIO);
        verifyNoMoreInteractions(repositorio, generadorHash);
    }

    private void verificarQueSoloConsultoLaExistencia() {
        // Si el administrador ya existe, el arranque debe conservar su cuenta y sus credenciales.
        verify(repositorio).existeAdministrador();
        verifyNoMoreInteractions(repositorio);
        verifyNoInteractions(generadorHash);
    }
}
