package com.simap.core.usuarios.application;

import com.simap.core.usuarios.domain.ValidacionAdministradorSemilla;

public class CrearAdministradorSemillaServicio implements CrearAdministradorSemilla {

    private final RepositorioAdministradorSemilla repositorio;
    private final GeneradorHashContrasena generadorHash;

    public CrearAdministradorSemillaServicio(
            RepositorioAdministradorSemilla repositorio, GeneradorHashContrasena generadorHash) {
        this.repositorio = repositorio;
        this.generadorHash = generadorHash;
    }

    @Override
    public void crear(String nombreCompleto, String correo, String contrasena) {
        // Las credenciales semilla solo son necesarias si todavía falta el administrador.
        if (repositorio.existeAdministrador()) {
            return;
        }

        ValidacionAdministradorSemilla.validar(nombreCompleto, correo, contrasena);
        String contrasenaHash = generadorHash.generar(contrasena);
        repositorio.crearActivoSiNoExiste(nombreCompleto, correo, contrasenaHash);
    }
}
