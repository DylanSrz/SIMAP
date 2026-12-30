package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.PaginaLecturas;
import com.simap.core.lecturas.domain.UmbralesMotor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

record LecturaMotorRespuesta(
        String deviceId,
        String codigoMotor,
        BigDecimal temperaturaC,
        BigDecimal humedadRelativaPct,
        Instant registradoEn,
        Instant recibidoEn,
        String origen,
        boolean fueraDeRango,
        Map<String, Object> extra) {

    static LecturaMotorRespuesta desde(LecturaRegistrada registrada) {
        LecturaSensor lectura = registrada.lectura();
        return new LecturaMotorRespuesta(
                lectura.deviceId(),
                lectura.codigoMotor(),
                lectura.temperaturaC(),
                lectura.humedadRelativaPct(),
                lectura.registradoEn(),
                lectura.recibidoEn(),
                lectura.origen().name(),
                registrada.fueraDeRango(),
                lectura.extra());
    }

    record UmbralesRespuesta(
            BigDecimal temperaturaAlertaC,
            BigDecimal temperaturaCriticaC,
            BigDecimal humedadMaximaPct) {

        static UmbralesRespuesta desde(UmbralesMotor umbrales) {
            return new UmbralesRespuesta(
                    umbrales.temperaturaAlertaC(),
                    umbrales.temperaturaCriticaC(),
                    umbrales.humedadMaximaPct());
        }
    }

    record LecturaActualRespuesta(
            String codigoInterno,
            String estadoMaquina,
            UmbralesRespuesta umbrales,
            LecturaMotorRespuesta lectura) {

        static LecturaActualRespuesta desde(LecturaActualMotor actual) {
            return new LecturaActualRespuesta(
                    actual.maquina().codigoInterno(),
                    actual.maquina().estado().name(),
                    UmbralesRespuesta.desde(actual.maquina().umbrales()),
                    actual.tieneLectura() ? LecturaMotorRespuesta.desde(actual.ultimaLectura()) : null);
        }
    }

    record PaginaRespuesta(
            String codigoInterno,
            Instant desde,
            Instant hasta,
            String orden,
            int pagina,
            int tamano,
            long totalElementos,
            long totalPaginas,
            boolean tieneSiguiente,
            boolean tieneAnterior,
            List<LecturaMotorRespuesta> elementos) {

        static PaginaRespuesta desde(ConsultaLecturasHistoricas consulta, PaginaLecturas resultado) {
            List<LecturaMotorRespuesta> items = resultado.elementos().stream()
                    .map(LecturaMotorRespuesta::desde)
                    .toList();
            return new PaginaRespuesta(
                    consulta.codigoInterno(),
                    consulta.desde(),
                    consulta.hasta(),
                    consulta.orden().name(),
                    resultado.pagina(),
                    resultado.tamano(),
                    resultado.totalElementos(),
                    resultado.totalPaginas(),
                    resultado.tieneSiguiente(),
                    resultado.tieneAnterior(),
                    items);
        }
    }
}
