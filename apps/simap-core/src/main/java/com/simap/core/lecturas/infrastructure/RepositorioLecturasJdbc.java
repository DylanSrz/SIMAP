package com.simap.core.lecturas.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.lecturas.application.RepositorioLecturas;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.OrigenLectura;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

class RepositorioLecturasJdbc implements RepositorioLecturas {

    private static final TypeReference<Map<String, Object>> TIPO_MAPA_EXTRA = new TypeReference<>() {};

    private static final String SQL_INSERTAR_SI_NO_EXISTE = """
            INSERT INTO lectura_sensor (
                dispositivo_iot_id,
                maquina_id,
                temperatura_c,
                humedad_relativa_pct,
                extra,
                origen,
                fuera_de_rango,
                registrado_en,
                recibido_en
            )
            VALUES (?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?)
            ON CONFLICT (dispositivo_iot_id, registrado_en) DO NOTHING
            """;

    private static final String SQL_LISTAR_RECIENTES = """
            SELECT l.maquina_id,
                   l.dispositivo_iot_id,
                   d.identificador_dispositivo,
                   m.codigo_interno,
                   l.temperatura_c,
                   l.humedad_relativa_pct,
                   l.registrado_en,
                   l.recibido_en,
                   l.origen,
                   l.fuera_de_rango,
                   l.extra
            FROM lectura_sensor l
            JOIN dispositivo_iot d ON d.id = l.dispositivo_iot_id
            JOIN maquina m ON m.id = l.maquina_id
            ORDER BY l.registrado_en DESC, l.id DESC
            LIMIT ?
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    RepositorioLecturasJdbc(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean guardarSiNoExiste(LecturaRegistrada lecturaRegistrada) {
        LecturaSensor lectura = lecturaRegistrada.lectura();
        String extraJson = serializarExtra(lectura.extra());
        OffsetDateTime registradoEn = OffsetDateTime.ofInstant(lectura.registradoEn(), ZoneOffset.UTC);
        OffsetDateTime recibidoEn = OffsetDateTime.ofInstant(lectura.recibidoEn(), ZoneOffset.UTC);

        int filas = jdbc.update(SQL_INSERTAR_SI_NO_EXISTE, ps -> {
            ps.setLong(1, lecturaRegistrada.dispositivoIotId());
            ps.setLong(2, lecturaRegistrada.maquinaId());
            ps.setObject(3, lectura.temperaturaC(), Types.NUMERIC);
            ps.setObject(4, lectura.humedadRelativaPct(), Types.NUMERIC);
            ps.setObject(5, extraJson, Types.VARCHAR);
            ps.setString(6, lectura.origen().name());
            ps.setBoolean(7, lecturaRegistrada.fueraDeRango());
            ps.setObject(8, registradoEn);
            ps.setObject(9, recibidoEn);
        });
        return filas > 0;
    }

    @Override
    public List<LecturaRegistrada> listarRecientes(int limite) {
        int limiteEfectivo = Math.max(1, limite);
        return jdbc.query(SQL_LISTAR_RECIENTES, (rs, rowNum) -> {
            var lectura = new LecturaSensor(
                    rs.getString("identificador_dispositivo"),
                    rs.getString("codigo_interno"),
                    rs.getBigDecimal("temperatura_c"),
                    rs.getBigDecimal("humedad_relativa_pct"),
                    rs.getObject("registrado_en", OffsetDateTime.class).toInstant(),
                    rs.getObject("recibido_en", OffsetDateTime.class).toInstant(),
                    OrigenLectura.valueOf(rs.getString("origen")),
                    deserializarExtra(rs.getString("extra")));
            return new LecturaRegistrada(
                    rs.getLong("maquina_id"),
                    rs.getLong("dispositivo_iot_id"),
                    lectura,
                    rs.getBoolean("fuera_de_rango"));
        }, limiteEfectivo);
    }

    private String serializarExtra(Map<String, Object> extra) {
        if (extra == null || extra.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(extra);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("No se pudo serializar el campo extra de la lectura", ex);
        }
    }

    private Map<String, Object> deserializarExtra(String extraJson) {
        if (extraJson == null || extraJson.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(extraJson, TIPO_MAPA_EXTRA);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("No se pudo deserializar el campo extra de lectura_sensor", ex);
        }
    }
}
