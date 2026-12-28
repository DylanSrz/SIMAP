package com.simap.core.lecturas.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "simap.mqtt")
record MqttPropiedades(
        boolean habilitado,
        String brokerUrl,
        String clientId,
        String topicoLecturas,
        int qos,
        String usuario,
        String contrasena) {}
