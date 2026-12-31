package com.simap.core.usuarios.application;

import com.simap.core.usuarios.domain.IdentidadAutenticable;
import com.simap.core.usuarios.domain.NormalizacionCorreo;

import java.util.Optional;

public class AutenticarUsuarioServicio implements AutenticarUsuario {

    private final RepositorioIdentidadesAutenticacion repositorio;
    private final VerificadorContrasena verificador;
    private final EmisorTokenAcceso emisor;

    public AutenticarUsuarioServicio(
            RepositorioIdentidadesAutenticacion repositorio, VerificadorContrasena verificador,
            EmisorTokenAcceso emisor) {
        this.repositorio = repositorio;
        this.verificador = verificador;
        this.emisor = emisor;
    }

    @Override
    public Optional<TokenAcceso> autenticar(Credenciales credenciales) {
        String correoNormalizado = NormalizacionCorreo.normalizar(credenciales.correo());
        var resultado = repositorio.buscarPorCorreoNormalizado(correoNormalizado);
        IdentidadAutenticable identidad = resultado instanceof RepositorioIdentidadesAutenticacion.Resultado.Unica unica
                ? unica.identidad() : null;

        String hash = identidad == null ? null : identidad.contrasenaHash();
        boolean contrasenaValida = verificador.verificar(credenciales.contrasena(), hash);
        if (!contrasenaValida || identidad == null || !identidad.habilitadaParaAutenticarse()) {
            return Optional.empty();
        }

        return Optional.of(emisor.emitir(identidad.usuarioId(), identidad.permisos()));
    }
}
