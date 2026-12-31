package com.simap.core.areas.application;

import com.simap.core.areas.domain.Area;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Coordina las reglas del dominio con las consultas y escrituras sobre áreas.
 */
public final class GestionarAreasServicio implements GestionarAreas {

    private final RepositorioAreas repositorio;
    private final ConsultarMotoresActivosDeArea motoresActivos;

    public GestionarAreasServicio(RepositorioAreas repositorio, ConsultarMotoresActivosDeArea motoresActivos) {
        this.repositorio = Objects.requireNonNull(repositorio, "Se requiere el repositorio de áreas");
        this.motoresActivos = Objects.requireNonNull(motoresActivos, "Se requiere la consulta de motores activos");
    }

    @Override
    public Area crear(String codigo, String nombre, String descripcion, Long areaPadreId) {
        Area nueva;
        try {
            nueva = Area.crear(codigo, nombre, descripcion, areaPadreId);
        } catch (IllegalArgumentException error) {
            throw new EntradaAreaInvalidaException(error);
        }
        if (repositorio.existePorNombre(nueva.nombre())) {
            throw new NombreAreaDuplicadoException(nueva.nombre());
        }
        if (repositorio.existePorCodigo(nueva.codigo())) {
            throw new CodigoAreaDuplicadoException(nueva.codigo());
        }
        if (nueva.areaPadreId() != null) {
            validarPadreActivo(nueva.areaPadreId());
        }
        return repositorio.guardarNueva(nueva);
    }

    @Override
    public Area consultar(long areaId) {
        if (areaId <= 0) {
            throw new EntradaAreaInvalidaException("El identificador del área debe ser positivo");
        }
        return repositorio.buscarPorId(areaId).orElseThrow(() -> new AreaNoEncontradaException(areaId));
    }

    @Override
    public List<Area> listar() {
        return repositorio.listar().stream()
                .sorted(Comparator.comparingLong(Area::id))
                .toList();
    }

    @Override
    public Area renombrar(long areaId, String nuevoNombre) {
        Area existente = consultar(areaId);
        // Se valida el cambio en una copia para conservar el área consultada si se rechaza el nombre.
        Area renombrada = copiar(existente);
        try {
            renombrada.renombrar(nuevoNombre);
        } catch (IllegalArgumentException error) {
            throw new EntradaAreaInvalidaException(error);
        }
        if (repositorio.existePorNombreExcluyendoArea(renombrada.nombre(), areaId)) {
            throw new NombreAreaDuplicadoException(renombrada.nombre());
        }
        return repositorio.actualizarNombre(areaId, renombrada.nombre())
                .orElseThrow(() -> new AreaNoEncontradaException(areaId));
    }

    @Override
    public Area desactivar(long areaId) {
        Area existente = consultar(areaId);
        Area desactivada = copiar(existente);
        desactivada.desactivar(motoresActivos.contarPorArea(areaId));
        if (!existente.activa()) {
            return existente;
        }
        return repositorio.marcarInactiva(areaId).orElseThrow(() -> new AreaNoEncontradaException(areaId));
    }

    private void validarPadreActivo(long padreId) {
        Area padre = repositorio.buscarPorId(padreId)
                .orElseThrow(() -> new AreaPadreNoEncontradaException(padreId));
        if (!padre.activa()) {
            throw new AreaPadreInactivaException();
        }
    }

    private static Area copiar(Area area) {
        return Area.reconstruir(area.id(), area.codigo(), area.nombre(), area.descripcion(),
                area.areaPadreId(), area.activa());
    }
}
