package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.application.RepositorioMaquinasLectura;
import com.simap.core.lecturas.domain.EstadoMaquina;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.UmbralesMotor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Types;
import java.util.Optional;

class RepositorioMaquinasLecturaJdbc implements RepositorioMaquinasLectura {

    private static final String SQL_BUSCAR_POR_CODIGO = """
            SELECT id,
                   codigo_interno,
                   estado,
                   umbral_temp_alerta_c,
                   umbral_temp_critica_c,
                   umbral_humedad_max_pct
            FROM maquina
            WHERE codigo_interno = ?
            """;

    private static final String SQL_ACTUALIZAR_UMBRALES = """
            UPDATE maquina
            SET umbral_temp_alerta_c = ?,
                umbral_temp_critica_c = ?,
                umbral_humedad_max_pct = ?,
                actualizado_en = NOW()
            WHERE codigo_interno = ?
            RETURNING id,
                      codigo_interno,
                      estado,
                      umbral_temp_alerta_c,
                      umbral_temp_critica_c,
                      umbral_humedad_max_pct
            """;

    private static final RowMapper<MaquinaMonitoreada> MAPPER = (rs, rowNum) -> new MaquinaMonitoreada(
            rs.getLong("id"),
            rs.getString("codigo_interno"),
            EstadoMaquina.valueOf(rs.getString("estado")),
            new UmbralesMotor(
                    rs.getBigDecimal("umbral_temp_alerta_c"),
                    rs.getBigDecimal("umbral_temp_critica_c"),
                    rs.getBigDecimal("umbral_humedad_max_pct")));

    private final JdbcTemplate jdbc;

    RepositorioMaquinasLecturaJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<MaquinaMonitoreada> buscarPorCodigoInterno(String codigoInterno) {
        return jdbc.query(SQL_BUSCAR_POR_CODIGO, MAPPER, codigoInterno).stream().findFirst();
    }

    @Override
    public Optional<MaquinaMonitoreada> actualizarUmbrales(String codigoInterno, UmbralesMotor umbrales) {
        return jdbc.query(
                SQL_ACTUALIZAR_UMBRALES,
                ps -> {
                    ps.setObject(1, umbrales.temperaturaAlertaC(), Types.NUMERIC);
                    ps.setObject(2, umbrales.temperaturaCriticaC(), Types.NUMERIC);
                    ps.setObject(3, umbrales.humedadMaximaPct(), Types.NUMERIC);
                    ps.setString(4, codigoInterno);
                },
                MAPPER).stream().findFirst();
    }
}
