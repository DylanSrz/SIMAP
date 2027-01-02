package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.CatalogoPermisos;
import com.simap.core.usuarios.domain.Permiso;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
class CatalogoPermisosJdbc implements CatalogoPermisos {

    private final JdbcTemplate jdbc;

    CatalogoPermisosJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Permiso> listar() {
        return jdbc.query("SELECT codigo, modulo, descripcion FROM permiso",
                (fila, numero) -> new Permiso(fila.getString("codigo"), fila.getString("modulo"),
                        fila.getString("descripcion")));
    }
}
