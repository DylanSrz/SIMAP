package com.simap.core.lecturas.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.lecturas.application.RepositorioConsultasLecturas;
import com.simap.core.lecturas.application.RepositorioLecturas;
import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.OrdenLecturas;
import com.simap.core.lecturas.domain.OrigenLectura;
import com.simap.core.lecturas.domain.PaginaLecturas;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

class RepositorioLecturasJdbc implements RepositorioLecturas, RepositorioConsultasLecturas {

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

    private static final String SQL_SELECCION_LECTURAS = """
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
            """;

    private static final String SQL_LISTAR_RECIENTES = SQL_SELECCION_LECTURAS + """
            ORDER BY l.registrado_en DESC, l.id DESC
            LIMIT ?
            """;

    private static final String SQL_ULTIMA_POR_MAQUINA = SQL_SELECCION_LECTURAS + """
            WHERE l.maquina_id = ?
            ORDER BY l.registrado_en DESC, l.id DESC
            LIMIT 1
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RowMapper<LecturaRegistrada> mapper;

    RepositorioLecturasJdbc(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.mapper = (rs, rowNum) -> {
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
        };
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
        return jdbc.query(SQL_LISTAR_RECIENTES, mapper, limiteEfectivo);
    }

    @Override
    public PaginaLecturas buscarPorMaquinaYRango(long maquinaId, ConsultaLecturasHistoricas consulta) {
        var filtroWhere = new StringBuilder("WHERE l.maquina_id = ? ");
        List<Object> parametrosFiltro = new ArrayList<>(3);
        parametrosFiltro.add(maquinaId);

        if (consulta.desde() != null) {
            filtroWhere.append("AND l.registrado_en >= ? ");
            parametrosFiltro.add(OffsetDateTime.ofInstant(consulta.desde(), ZoneOffset.UTC));
        }
        if (consulta.hasta() != null) {
            filtroWhere.append("AND l.registrado_en <= ? ");
            parametrosFiltro.add(OffsetDateTime.ofInstant(consulta.hasta(), ZoneOffset.UTC));
        }

        String sqlConteo = "SELECT COUNT(*) FROM lectura_sensor l " + filtroWhere;
        Long totalConsultado = jdbc.queryForObject(sqlConteo, Long.class, parametrosFiltro.toArray());
        long total = totalConsultado == null ? 0L : totalConsultado;

        if (total == 0L || consulta.offset() >= total) {
            return new PaginaLecturas(List.of(), consulta.pagina(), consulta.tamano(), total);
        }

        String clausulaOrden = consulta.orden() == OrdenLecturas.ASC
                ? "ORDER BY l.registrado_en ASC, l.id ASC "
                : "ORDER BY l.registrado_en DESC, l.id DESC ";
        String sqlPagina = SQL_SELECCION_LECTURAS + filtroWhere + clausulaOrden + "LIMIT ? OFFSET ?";

        List<Object> parametrosPagina = new ArrayList<>(parametrosFiltro.size() + 2);
        parametrosPagina.addAll(parametrosFiltro);
        parametrosPagina.add(consulta.tamano());
        parametrosPagina.add(consulta.offset());

        List<LecturaRegistrada> elementos = jdbc.query(sqlPagina, mapper, parametrosPagina.toArray());
        long totalAjustado = Math.max(total, elementos.size());
        return new PaginaLecturas(elementos, consulta.pagina(), consulta.tamano(), totalAjustado);
    }

    @Override
    public Optional<LecturaRegistrada> buscarUltimaPorMaquina(long maquinaId) {
        return jdbc.query(SQL_ULTIMA_POR_MAQUINA, mapper, maquinaId).stream().findFirst();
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
