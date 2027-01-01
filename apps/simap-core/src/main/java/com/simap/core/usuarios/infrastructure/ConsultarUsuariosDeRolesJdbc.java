package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.ConsultarUsuariosDeRoles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ConsultarUsuariosDeRolesJdbc implements ConsultarUsuariosDeRoles {

    private final JdbcTemplate jdbc;

    ConsultarUsuariosDeRolesJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean tieneUsuariosAsociados(long rolId) {
        return jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM usuario WHERE rol_id = ?)", Boolean.class, rolId);
    }

    @Override
    public boolean existeUsuarioActivoConPermiso(String codigoPermiso) {
        return jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM usuario u
                    JOIN rol r ON r.id = u.rol_id
                    JOIN rol_permiso rp ON rp.rol_id = r.id
                    JOIN permiso p ON p.id = rp.permiso_id
                    WHERE u.activo AND r.activo AND p.codigo = ?
                )
                """, Boolean.class, codigoPermiso);
    }
}
