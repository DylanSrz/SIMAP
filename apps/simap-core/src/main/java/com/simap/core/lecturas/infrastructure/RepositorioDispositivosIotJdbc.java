package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.application.RepositorioDispositivosIot;
import com.simap.core.lecturas.domain.DispositivoIot;
import com.simap.core.lecturas.domain.EstadoDispositivoIot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

class RepositorioDispositivosIotJdbc implements RepositorioDispositivosIot {

    private static final Logger LOG = LoggerFactory.getLogger(RepositorioDispositivosIotJdbc.class);

    private static final String SQL_BUSCAR_POR_IDENTIFICADOR = """
            SELECT id,
                   maquina_id,
                   identificador_dispositivo,
                   estado
            FROM dispositivo_iot
            WHERE identificador_dispositivo = ?
            """;

    private static final String SQL_INSERTAR_SI_NO_EXISTE = """
            INSERT INTO dispositivo_iot (
                maquina_id,
                identificador_dispositivo,
                nombre,
                estado,
                ultima_conexion_en
            )
            VALUES (?, ?, ?, 'ACTIVO', ?)
            ON CONFLICT (identificador_dispositivo) DO NOTHING
            """;

    private static final String SQL_REGISTRAR_ACTIVIDAD = """
            UPDATE dispositivo_iot
            SET ultima_conexion_en = ?,
                estado = CASE WHEN estado = 'DESCONECTADO' THEN 'ACTIVO' ELSE estado END,
                actualizado_en = NOW()
            WHERE id = ?
            """;

    private static final RowMapper<DispositivoIot> MAPPER = (rs, rowNum) -> new DispositivoIot(
            rs.getLong("id"),
            rs.getLong("maquina_id"),
            rs.getString("identificador_dispositivo"),
            EstadoDispositivoIot.valueOf(rs.getString("estado")));

    private final JdbcTemplate jdbc;

    RepositorioDispositivosIotJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<DispositivoIot> buscarPorIdentificador(String identificadorDispositivo) {
        return jdbc.query(SQL_BUSCAR_POR_IDENTIFICADOR, MAPPER, identificadorDispositivo).stream().findFirst();
    }

    @Override
    public DispositivoIot registrarSiNoExiste(long maquinaId, String identificadorDispositivo, Instant conectadoEn) {
        OffsetDateTime instanteUtc = OffsetDateTime.ofInstant(conectadoEn, ZoneOffset.UTC);
        int insertadas = jdbc.update(
                SQL_INSERTAR_SI_NO_EXISTE,
                maquinaId,
                identificadorDispositivo,
                identificadorDispositivo,
                instanteUtc);
        if (insertadas > 0) {
            LOG.info(
                    "Dispositivo IoT registrado automáticamente [deviceId={}, maquinaId={}]",
                    identificadorDispositivo,
                    maquinaId);
        }
        return buscarPorIdentificador(identificadorDispositivo)
                .orElseThrow(() -> new IllegalStateException(
                        "No se pudo recuperar el dispositivo IoT registrado: " + identificadorDispositivo));
    }

    @Override
    public void registrarActividad(long dispositivoId, Instant conectadoEn) {
        OffsetDateTime instanteUtc = OffsetDateTime.ofInstant(conectadoEn, ZoneOffset.UTC);
        jdbc.update(SQL_REGISTRAR_ACTIVIDAD, instanteUtc, dispositivoId);
    }
}
