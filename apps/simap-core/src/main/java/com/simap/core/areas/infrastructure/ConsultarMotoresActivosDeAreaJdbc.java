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
        // UNION visita cada identificador una sola vez, incluso si hay un ciclo previo.
        return jdbc.queryForObject("""
                WITH RECURSIVE subarbol(id) AS (
                    SELECT id FROM area WHERE id = ?
                    UNION
                    SELECT hija.id
                    FROM area hija JOIN subarbol padre ON hija.area_padre_id = padre.id
                )
                SELECT COUNT(*)
                FROM maquina m JOIN subarbol a ON a.id = m.area_id
                WHERE m.estado IN ('ACTIVA', 'EN_MANTENIMIENTO')
                """, Long.class, areaId);
    }
}
