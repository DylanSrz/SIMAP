package com.simap.core.lecturas.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.lecturas.application.ConfigurarUmbralesMotor;
import com.simap.core.lecturas.application.ConfigurarUmbralesMotorServicio;
import com.simap.core.lecturas.application.ConsultarLecturasMotor;
import com.simap.core.lecturas.application.ConsultarLecturasMotorServicio;
import com.simap.core.lecturas.application.ConsultarLecturasRecientes;
import com.simap.core.lecturas.application.ProcesarLecturaMqtt;
import com.simap.core.lecturas.application.ProcesarLecturaMqttServicio;
import com.simap.core.lecturas.application.PublicadorLecturasEnVivo;
import com.simap.core.lecturas.application.RepositorioConsultasLecturas;
import com.simap.core.lecturas.application.RepositorioDispositivosIot;
import com.simap.core.lecturas.application.RepositorioLecturas;
import com.simap.core.lecturas.application.RepositorioMaquinasLectura;
import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.PaginaLecturas;
import org.eclipse.paho.client.mqttv3.IMqttAsyncClient;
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
import org.springframework.integration.mqtt.core.ClientManager;
import org.springframework.integration.mqtt.core.Mqttv3ClientManager;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.Optional;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({MqttPropiedades.class, LecturasSsePropiedades.class})
class MqttLecturasConfiguracion {

    static final String CANAL_LECTURAS_ENTRADA = "mqttLecturasEntradaChannel";
    static final int LIMITE_LECTURAS_RECIENTES = 200;

    private static final Logger LOG = LoggerFactory.getLogger(MqttLecturasConfiguracion.class);

    @Bean
    RepositorioMaquinasLectura repositorioMaquinasLectura(JdbcTemplate jdbc) {
        return new RepositorioMaquinasLecturaJdbc(jdbc);
    }

    @Bean
    RepositorioDispositivosIot repositorioDispositivosIot(JdbcTemplate jdbc) {
        return new RepositorioDispositivosIotJdbc(jdbc);
    }

    @Bean
    RepositorioLecturasJdbc repositorioLecturas(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        return new RepositorioLecturasJdbc(jdbc, objectMapper);
    }

    @Bean
    BrokerLecturasSse brokerLecturasSse(LecturasSsePropiedades propiedades, Clock relojAplicacion) {
        return new BrokerLecturasSse(propiedades, relojAplicacion);
    }

    @Bean
    PublicadorLecturasEnVivo publicadorLecturasEnVivo(BrokerLecturasSse brokerSse) {
        return lectura -> {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        brokerSse.difundir(lectura);
                    }
                });
            } else {
                brokerSse.difundir(lectura);
            }
        };
    }

    @Bean
    ProcesarLecturaMqtt procesarLecturaMqtt(
            RepositorioMaquinasLectura repositorioMaquinas,
            RepositorioDispositivosIot repositorioDispositivos,
            RepositorioLecturas repositorioLecturas,
            PublicadorLecturasEnVivo publicadorLecturas,
            TransactionTemplate transactionTemplate) {
        var servicio = new ProcesarLecturaMqttServicio(
                repositorioMaquinas,
                repositorioDispositivos,
                repositorioLecturas,
                publicadorLecturas);
        return (codigoEnTopico, lectura) ->
                transactionTemplate.execute(status -> servicio.procesar(codigoEnTopico, lectura));
    }

    @Bean
    ConsultarLecturasMotor consultarLecturasMotor(
            RepositorioMaquinasLectura repositorioMaquinas,
            RepositorioConsultasLecturas repositorioConsultas,
            PlatformTransactionManager transactionManager) {
        var servicio = new ConsultarLecturasMotorServicio(repositorioMaquinas, repositorioConsultas);
        var txSoloLectura = new TransactionTemplate(transactionManager);
        txSoloLectura.setReadOnly(true);
        txSoloLectura.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);

        return new ConsultarLecturasMotor() {
            @Override
            public Optional<PaginaLecturas> consultarHistorico(ConsultaLecturasHistoricas consulta) {
                return txSoloLectura.execute(status -> servicio.consultarHistorico(consulta));
            }

            @Override
            public Optional<LecturaActualMotor> consultarActual(String codigoInterno) {
                return servicio.consultarActual(codigoInterno);
            }
        };
    }

    @Bean
    ConfigurarUmbralesMotor configurarUmbralesMotor(
            RepositorioMaquinasLectura repositorioMaquinas,
            TransactionTemplate transactionTemplate) {
        var servicio = new ConfigurarUmbralesMotorServicio(repositorioMaquinas);
        return new ConfigurarUmbralesMotor() {
            @Override
            public Optional<MaquinaMonitoreada> consultar(String codigoInterno) {
                return servicio.consultar(codigoInterno);
            }

            @Override
            public Optional<MaquinaMonitoreada> configurar(String codigoInterno, CambioUmbrales cambio) {
                return transactionTemplate.execute(status -> servicio.configurar(codigoInterno, cambio));
            }
        };
    }

    @Bean
    ConsultarLecturasRecientes consultarLecturasRecientes(RepositorioLecturas repositorioLecturas) {
        return () -> repositorioLecturas.listarRecientes(LIMITE_LECTURAS_RECIENTES);
    }

    @Bean(name = CANAL_LECTURAS_ENTRADA)
    MessageChannel mqttLecturasEntradaChannel() {
        return new DirectChannel();
    }

    @Bean
    ConsumidorMqttLecturas consumidorMqttLecturas(
            ProcesarLecturaMqtt procesarLecturaMqtt,
            ObjectMapper objectMapper,
            MqttPropiedades propiedades) {
        return new ConsumidorMqttLecturas(
                procesarLecturaMqtt,
                objectMapper,
                Clock.systemUTC(),
                propiedades.topicoLecturas());
    }

    @Bean
    @ServiceActivator(inputChannel = CANAL_LECTURAS_ENTRADA)
    MessageHandler manejadorMqttLecturas(ConsumidorMqttLecturas consumidor) {
        return consumidor::consumir;
    }

    @Bean
    @ConditionalOnProperty(prefix = "simap.mqtt", name = "habilitado", havingValue = "true")
    ClientManager<IMqttAsyncClient, MqttConnectOptions> mqttClientManager(MqttPropiedades propiedades) {
        var opciones = new MqttConnectOptions();
        opciones.setServerURIs(new String[]{propiedades.brokerUrl()});
        opciones.setAutomaticReconnect(true);
        opciones.setCleanSession(false);
        opciones.setConnectionTimeout(10);
        opciones.setKeepAliveInterval(30);
        if (propiedades.usuario() != null && !propiedades.usuario().isBlank()) {
            opciones.setUserName(propiedades.usuario());
            if (propiedades.contrasena() != null) {
                opciones.setPassword(propiedades.contrasena().toCharArray());
            }
        }
        return new Mqttv3ClientManager(opciones, propiedades.clientId());
    }

    @Bean
    @ConditionalOnProperty(prefix = "simap.mqtt", name = "habilitado", havingValue = "true")
    MessageProducer adaptadorMqttLecturas(
            MqttPropiedades propiedades,
            ClientManager<IMqttAsyncClient, MqttConnectOptions> clientManager,
            MessageChannel mqttLecturasEntradaChannel) {
        var adaptador = new MqttPahoMessageDrivenChannelAdapter(
                clientManager,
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
