package com.simap.core.lecturas.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.lecturas.application.AlmacenLecturas;
import com.simap.core.lecturas.application.ConsultarLecturasRecientes;
import com.simap.core.lecturas.application.ProcesarLecturaMqtt;
import com.simap.core.lecturas.application.ProcesarLecturaMqttServicio;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.core.MessageProducer;
import org.springframework.integration.mqtt.core.DefaultMqttPahoClientFactory;
import org.springframework.integration.mqtt.core.MqttPahoClientFactory;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MqttPropiedades.class)
class MqttLecturasConfiguracion {

    static final String CANAL_LECTURAS_ENTRADA = "mqttLecturasEntradaChannel";
    private static final Logger LOG = LoggerFactory.getLogger(MqttLecturasConfiguracion.class);

    @Bean
    AlmacenLecturas almacenLecturas() {
        return new AlmacenLecturasEnMemoria();
    }

    @Bean
    ProcesarLecturaMqtt procesarLecturaMqtt(AlmacenLecturas almacen) {
        return new ProcesarLecturaMqttServicio(almacen);
    }

    @Bean
    ConsultarLecturasRecientes consultarLecturasRecientes(AlmacenLecturas almacen) {
        return almacen::listarRecientes;
    }

    @Bean(name = CANAL_LECTURAS_ENTRADA)
    MessageChannel mqttLecturasEntradaChannel() {
        return new DirectChannel();
    }

    @Bean
    ConsumidorMqttLecturas consumidorMqttLecturas(
            ProcesarLecturaMqtt procesarLecturaMqtt,
            ObjectMapper objectMapper) {
        return new ConsumidorMqttLecturas(procesarLecturaMqtt, objectMapper, Clock.systemUTC());
    }

    @Bean
    @ServiceActivator(inputChannel = CANAL_LECTURAS_ENTRADA)
    MessageHandler manejadorMqttLecturas(ConsumidorMqttLecturas consumidor) {
        return consumidor::consumir;
    }

    @Bean
    @ConditionalOnProperty(prefix = "simap.mqtt", name = "habilitado", havingValue = "true")
    MqttPahoClientFactory mqttPahoClientFactory(MqttPropiedades propiedades) {
        var opciones = new MqttConnectOptions();
        opciones.setServerURIs(new String[]{propiedades.brokerUrl()});
        opciones.setCleanSession(false);
        opciones.setConnectionTimeout(10);
        opciones.setKeepAliveInterval(60);
        if (propiedades.usuario() != null && !propiedades.usuario().isBlank()) {
            opciones.setUserName(propiedades.usuario());
            if (propiedades.contrasena() != null) {
                opciones.setPassword(propiedades.contrasena().toCharArray());
            }
        }
        var fabrica = new DefaultMqttPahoClientFactory();
        fabrica.setConnectionOptions(opciones);
        return fabrica;
    }

    @Bean
    @ConditionalOnProperty(prefix = "simap.mqtt", name = "habilitado", havingValue = "true")
    MessageProducer adaptadorMqttLecturas(
            MqttPropiedades propiedades,
            MqttPahoClientFactory fabrica,
            MessageChannel mqttLecturasEntradaChannel) {
        var adaptador = new MqttPahoMessageDrivenChannelAdapter(
                propiedades.clientId(),
                fabrica,
                propiedades.topicoLecturas());
        adaptador.setCompletionTimeout(5000);
        adaptador.setConverter(new DefaultPahoMessageConverter());
        adaptador.setQos(propiedades.qos());
        adaptador.setOutputChannel(mqttLecturasEntradaChannel);
        LOG.info(
                "Suscriptor MQTT configurado [broker={}, clientId={}, topico={}, qos={}]",
                propiedades.brokerUrl(),
                propiedades.clientId(),
                propiedades.topicoLecturas(),
                propiedades.qos());
        return adaptador;
    }
}
