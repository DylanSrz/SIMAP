package com.simap.core.areas.infrastructure;

import com.simap.core.areas.application.ConsultarMotoresActivosDeArea;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ConsultarMotoresActivosDeAreaJdbc implements ConsultarMotoresActivosDeArea {

    private final JdbcTemplate jdbc;

    ConsultarMotoresActivosDeAreaJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long contarPorArea(long areaId) {
        // La clasificación de estados debe confirmarse con la HU de registro de motores.
        return jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM maquina
                WHERE area_id = ?
                  AND estado IN ('ACTIVA', 'EN_MANTENIMIENTO')
                """, Long.class, areaId);
    }
}
