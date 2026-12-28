package com.simap.core.lecturas.infrastructure;

import java.math.BigDecimal;
import java.util.Map;

record PayloadLecturaMqtt(
        String deviceId,
        String codigoMotor,
        BigDecimal temperaturaC,
        BigDecimal humedadRelativaPct,
        String timestamp,
        String origen,
        Map<String, Object> extra) {}
