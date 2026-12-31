package com.simap.core.usuarios.application;

import com.simap.core.usuarios.domain.IdentidadAutenticable;

import java.util.Objects;

public interface RepositorioIdentidadesAutenticacion {

    /**
     * Busca por correo normalizado, incluso entre cuentas inactivas. Si varias cuentas coinciden,
     * devuelve Ambigua. Un correo ausente se trata como Inexistente y los fallos operativos se propagan sin datos sensibles.
     */
    Resultado buscarPorCorreoNormalizado(String correoNormalizado);

    sealed interface Resultado {

        record Unica(IdentidadAutenticable identidad) implements Resultado {

            public Unica {
                Objects.requireNonNull(identidad, "Se requiere la identidad encontrada");
            }
        }

        record Inexistente() implements Resultado {}

        record Ambigua() implements Resultado {}
    }
}
