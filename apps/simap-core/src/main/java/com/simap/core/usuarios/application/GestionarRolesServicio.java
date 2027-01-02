package com.simap.core.usuarios.application;

import com.simap.core.usuarios.domain.Permiso;
import com.simap.core.usuarios.domain.Rol;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public final class GestionarRolesServicio implements GestionarRoles {

    private final RepositorioRoles repositorio;
    private final CatalogoPermisos catalogo;
    private final ConsultarUsuariosDeRoles usuarios;
    private final EjecutarEscrituraRoles escritura;

    public GestionarRolesServicio(RepositorioRoles repositorio, CatalogoPermisos catalogo,
                                 ConsultarUsuariosDeRoles usuarios, EjecutarEscrituraRoles escritura) {
        this.repositorio = repositorio;
        this.catalogo = catalogo;
        this.usuarios = usuarios;
        this.escritura = escritura;
    }

    @Override
    public Rol consultar(long rolId) {
        if (rolId <= 0) {
            throw new EntradaRolInvalidaException("El identificador del rol debe ser positivo");
        }
        return repositorio.buscarPorId(rolId).orElseThrow(() -> new RolNoEncontradoException(rolId));
    }

    @Override
    public List<Rol> listar() {
        return repositorio.listar().stream().sorted(Comparator.comparingLong(Rol::id)).toList();
    }

    @Override
    public List<Permiso> listarPermisos() {
        return catalogo.listar().stream().sorted(Comparator.comparing(Permiso::codigo)).toList();
    }

    @Override
    public Rol crear(String nombre, String descripcion, Set<String> permisos) {
        return escribir(() -> {
            Rol nuevo;
            try {
                nuevo = Rol.crear(nombre, descripcion, permisos);
            } catch (IllegalArgumentException error) {
                throw new EntradaRolInvalidaException(error);
            }
            validarDefinicion(nuevo);
            return repositorio.guardarNuevo(nuevo);
        });
    }

    @Override
    public Rol editar(long rolId, String nombre, String descripcion, boolean activo, Set<String> permisos) {
        return escribir(() -> {
            Rol existente = consultar(rolId);
            Rol editado;
            try {
                editado = existente.editar(nombre, descripcion, activo, permisos);
            } catch (IllegalArgumentException error) {
                throw new EntradaRolInvalidaException(error);
            }
            if (existente.esPlantilla() && usuarios.tieneUsuariosAsociados(rolId)) {
                throw new RolConUsuariosAsociadosException(rolId);
            }
            validarDefinicion(editado);
            return repositorio.actualizar(editado);
        });
    }

    @Override
    public void eliminar(long rolId) {
        escribir(() -> {
            consultar(rolId).validarModificable();
            if (usuarios.tieneUsuariosAsociados(rolId)) {
                throw new RolConUsuariosAsociadosException(rolId);
            }
            repositorio.eliminar(rolId);
            return null;
        });
    }

    private void validarDefinicion(Rol rol) {
        Set<String> codigos = catalogo.listar().stream().map(Permiso::codigo).collect(Collectors.toSet());
        if (!codigos.containsAll(rol.permisos())) {
            throw new EntradaRolInvalidaException("El rol contiene permisos que no existen en el catálogo");
        }
        if (repositorio.existePorClaveNombre(Rol.claveNombre(rol.nombre()), rol.id())) {
            throw new NombreRolDuplicadoException(rol.nombre());
        }
    }

    private <T> T escribir(Supplier<T> operacion) {
        return escritura.ejecutar(() -> {
            T resultado = operacion.get();
            if (!usuarios.existeUsuarioActivoConPermiso(Permiso.ROL_GESTIONAR)) {
                throw new SinGestorActivoException();
            }
            return resultado;
        });
    }
}
