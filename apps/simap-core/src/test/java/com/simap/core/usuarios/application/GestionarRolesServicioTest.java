package com.simap.core.usuarios.application;

import com.simap.core.usuarios.domain.Permiso;
import com.simap.core.usuarios.domain.Rol;
import com.simap.core.usuarios.domain.RolDeSistemaException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GestionarRolesServicioTest {

    private static final Permiso MAQUINA_VER = new Permiso("MAQUINA_VER", "inventario", "Ver la ficha");
    private static final Permiso ROL_GESTIONAR = new Permiso(Permiso.ROL_GESTIONAR, "usuarios", "Gestionar roles");
    private static final Set<String> PERMISOS_LECTURA = Set.of(MAQUINA_VER.codigo());
    private static final Set<String> PERMISOS_GESTOR = Set.of(ROL_GESTIONAR.codigo());

    private final RepositorioRoles repositorio = mock(RepositorioRoles.class);
    private final CatalogoPermisos catalogo = mock(CatalogoPermisos.class);
    private final ConsultarUsuariosDeRoles usuarios = mock(ConsultarUsuariosDeRoles.class);
    private final EjecutarEscrituraRoles escritura = mock(EjecutarEscrituraRoles.class);
    private final GestionarRoles servicio = new GestionarRolesServicio(repositorio, catalogo, usuarios, escritura);

    @BeforeEach
    void prepararPuertos() {
        when(escritura.ejecutar(any())).thenAnswer(invocacion -> invocacion.<Supplier<?>>getArgument(0).get());
        when(catalogo.listar()).thenReturn(List.of(ROL_GESTIONAR, MAQUINA_VER));
    }

    @Test
    void consultaElDetalleYListaLosRolesIncluidosLosInactivos() {
        Rol inactivo = rol(6, false);
        Rol activo = rol(4, true);
        when(repositorio.buscarPorId(6L)).thenReturn(Optional.of(inactivo));
        when(repositorio.listar()).thenReturn(List.of(inactivo, activo));

        assertSame(inactivo, servicio.consultar(6L));
        assertEquals(List.of(activo, inactivo), servicio.listar());
        verifyNoInteractions(escritura, usuarios);
    }

    @Test
    void listaElCatalogoPorCodigo() {
        assertEquals(List.of(MAQUINA_VER, ROL_GESTIONAR), servicio.listarPermisos());
        verifyNoInteractions(escritura, repositorio, usuarios);
    }

    @Test
    void distingueUnIdInvalidoDeUnRolInexistente() {
        assertThrows(EntradaRolInvalidaException.class, () -> servicio.consultar(0));
        verifyNoInteractions(repositorio);
        assertThrows(RolNoEncontradoException.class, () -> servicio.consultar(99));
        assertThrows(RolNoEncontradoException.class, () -> servicio.editar(99, "Nuevo", "", true, PERMISOS_LECTURA));
        assertThrows(RolNoEncontradoException.class, () -> servicio.eliminar(99));
    }

    @Test
    void creaUnRolConElNombreNormalizadoYDevuelveLaIdentidadAsignada() {
        Rol nuevo = new Rol(null, "Jefe de planta", "", false, false, true, PERMISOS_LECTURA);
        Rol guardado = new Rol(5L, nuevo.nombre(), "", false, false, true, PERMISOS_LECTURA);
        when(repositorio.guardarNuevo(nuevo)).thenReturn(guardado);
        hayGestorActivo();

        assertSame(guardado, servicio.crear(" Jefe  de\tplanta ", "", PERMISOS_LECTURA));

        var orden = inOrder(escritura, repositorio, usuarios);
        orden.verify(escritura).ejecutar(any());
        orden.verify(repositorio).existePorClaveNombre("jefe de planta", null);
        orden.verify(repositorio).guardarNuevo(nuevo);
        orden.verify(usuarios).existeUsuarioActivoConPermiso(ROL_GESTIONAR.codigo());
    }

    @Test
    void rechazaUnNombreDuplicadoAunqueCambienLosEspaciosYLasMayusculas() {
        when(repositorio.existePorClaveNombre("jefe de planta", null)).thenReturn(true);

        assertThrows(NombreRolDuplicadoException.class,
                () -> servicio.crear(" JEFE   de Planta ", "", PERMISOS_LECTURA));

        verify(repositorio, never()).guardarNuevo(any());
    }

    @Test
    void rechazaUnaEdicionQueUsaElNombreDeOtroRol() {
        when(repositorio.buscarPorId(4L)).thenReturn(Optional.of(rol(4, true)));
        when(repositorio.existePorClaveNombre("supervisor", 4L)).thenReturn(true);

        assertThrows(NombreRolDuplicadoException.class,
                () -> servicio.editar(4L, "SUPERVISOR", "", true, PERMISOS_LECTURA));

        verify(repositorio, never()).actualizar(any());
    }

    @Test
    void rechazaUnaCreacionConDatosInvalidosYUnaEdicionConCodigosAjenosAlCatalogo() {
        when(repositorio.buscarPorId(4L)).thenReturn(Optional.of(rol(4, true)));

        assertThrows(EntradaRolInvalidaException.class, () -> servicio.crear("Rol", "", Set.of()));
        assertThrows(EntradaRolInvalidaException.class,
                () -> servicio.crear("Rol", "", Set.of(" maquina_ver ")));
        assertThrows(EntradaRolInvalidaException.class,
                () -> servicio.editar(4L, "Rol", "", true, Set.of("MAQUINA_VER", "INEXISTENTE")));

        verify(repositorio, never()).guardarNuevo(any());
        verify(repositorio, never()).actualizar(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void editaUnaPlantillaSinUsuariosOUnRolPersonalizadoConUsuarios(boolean plantilla) {
        Rol existente = new Rol(4L, "OPERADOR", "", false, plantilla, true, PERMISOS_GESTOR);
        Rol editada = new Rol(4L, "Operador", "Turno nocturno", false, plantilla, false, PERMISOS_LECTURA);
        when(repositorio.buscarPorId(4L)).thenReturn(Optional.of(existente));
        when(usuarios.tieneUsuariosAsociados(4L)).thenReturn(!plantilla);
        when(repositorio.actualizar(editada)).thenReturn(editada);
        hayGestorActivo();

        assertSame(editada, servicio.editar(4L, " Operador ", "Turno nocturno", false, PERMISOS_LECTURA));

        verify(repositorio).existePorClaveNombre("operador", 4L);
        if (plantilla) {
            verify(usuarios).tieneUsuariosAsociados(4L);
        } else {
            verify(usuarios, never()).tieneUsuariosAsociados(4L);
        }
    }

    @Test
    void rechazaEditarUnaPlantillaConUsuariosAsociados() {
        Rol plantilla = new Rol(4L, "OPERADOR", "", false, true, true, PERMISOS_LECTURA);
        when(repositorio.buscarPorId(4L)).thenReturn(Optional.of(plantilla));
        when(usuarios.tieneUsuariosAsociados(4L)).thenReturn(true);

        assertThrows(RolConUsuariosAsociadosException.class,
                () -> servicio.editar(4L, "Operador local", "", false, PERMISOS_LECTURA));

        var orden = inOrder(escritura, repositorio, usuarios);
        orden.verify(escritura).ejecutar(any());
        orden.verify(repositorio).buscarPorId(4L);
        orden.verify(usuarios).tieneUsuariosAsociados(4L);
        verify(repositorio, never()).actualizar(any());
    }

    @Test
    void rechazaEditarYEliminarUnRolDeSistema() {
        Rol administrador = new Rol(1L, "ADMINISTRADOR", "", true, false, true, PERMISOS_GESTOR);
        when(repositorio.buscarPorId(1L)).thenReturn(Optional.of(administrador));

        assertThrows(RolDeSistemaException.class,
                () -> servicio.editar(1L, "Otro", "", true, PERMISOS_LECTURA));
        assertThrows(RolDeSistemaException.class, () -> servicio.eliminar(1L));

        verify(repositorio, never()).actualizar(any());
        verify(repositorio, never()).eliminar(1L);
        verifyNoInteractions(usuarios);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechazaEliminarUnRolConUsuariosCualquieraSeaElEstadoDelRol(boolean activo) {
        when(repositorio.buscarPorId(4L)).thenReturn(Optional.of(rol(4, activo)));
        when(usuarios.tieneUsuariosAsociados(4L)).thenReturn(true);

        assertThrows(RolConUsuariosAsociadosException.class, () -> servicio.eliminar(4L));

        verify(repositorio, never()).eliminar(4L);
    }

    @Test
    void eliminaUnRolSinUsuariosCuandoQuedaUnGestorActivo() {
        when(repositorio.buscarPorId(4L)).thenReturn(Optional.of(rol(4, false)));
        hayGestorActivo();

        servicio.eliminar(4L);

        var orden = inOrder(escritura, repositorio, usuarios);
        orden.verify(escritura).ejecutar(any());
        orden.verify(repositorio).buscarPorId(4L);
        orden.verify(usuarios).tieneUsuariosAsociados(4L);
        orden.verify(repositorio).eliminar(4L);
        orden.verify(usuarios).existeUsuarioActivoConPermiso(ROL_GESTIONAR.codigo());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechazaRetirarElPermisoODesactivarElRolDelUltimoGestorDentroDeLaTransaccion(boolean activo) {
        Rol gestor = new Rol(4L, "Jefe", "", false, false, true, PERMISOS_GESTOR);
        Set<String> permisos = activo ? PERMISOS_LECTURA : PERMISOS_GESTOR;
        Rol editado = new Rol(4L, "Jefe", "", false, false, activo, permisos);
        when(repositorio.buscarPorId(4L)).thenReturn(Optional.of(gestor));
        when(repositorio.actualizar(editado)).thenReturn(editado);
        doAnswer(invocacion -> {
            Supplier<?> operacion = invocacion.getArgument(0);
            throw assertThrows(SinGestorActivoException.class, operacion::get);
        }).when(escritura).ejecutar(any());

        assertThrows(SinGestorActivoException.class,
                () -> servicio.editar(4L, "Jefe", "", activo, permisos));

        var orden = inOrder(escritura, repositorio, usuarios);
        orden.verify(escritura).ejecutar(any());
        orden.verify(repositorio).buscarPorId(4L);
        orden.verify(repositorio).actualizar(editado);
        orden.verify(usuarios).existeUsuarioActivoConPermiso(ROL_GESTIONAR.codigo());
    }

    private void hayGestorActivo() {
        when(usuarios.existeUsuarioActivoConPermiso(ROL_GESTIONAR.codigo())).thenReturn(true);
    }

    private static Rol rol(long id, boolean activo) {
        return new Rol(id, "Rol " + id, "", false, false, activo, PERMISOS_LECTURA);
    }
}
