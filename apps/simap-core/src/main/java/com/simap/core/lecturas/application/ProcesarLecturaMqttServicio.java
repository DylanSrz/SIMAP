package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.DispositivoIot;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;

public class ProcesarLecturaMqttServicio implements ProcesarLecturaMqtt {

    private final RepositorioMaquinasLectura repositorioMaquinas;
    private final RepositorioDispositivosIot repositorioDispositivos;
    private final RepositorioLecturas repositorioLecturas;
    private final PublicadorLecturasEnVivo publicadorLecturas;

    public ProcesarLecturaMqttServicio(
            RepositorioMaquinasLectura repositorioMaquinas,
            RepositorioDispositivosIot repositorioDispositivos,
            RepositorioLecturas repositorioLecturas) {
        this(repositorioMaquinas, repositorioDispositivos, repositorioLecturas, PublicadorLecturasEnVivo.SIN_ACCION);
    }

    public ProcesarLecturaMqttServicio(
            RepositorioMaquinasLectura repositorioMaquinas,
            RepositorioDispositivosIot repositorioDispositivos,
            RepositorioLecturas repositorioLecturas,
            PublicadorLecturasEnVivo publicadorLecturas) {
        if (repositorioMaquinas == null) {
            throw new IllegalArgumentException("Se requiere el repositorio de máquinas");
        }
        if (repositorioDispositivos == null) {
            throw new IllegalArgumentException("Se requiere el repositorio de dispositivos IoT");
        }
        if (repositorioLecturas == null) {
            throw new IllegalArgumentException("Se requiere el repositorio de lecturas");
        }
        if (publicadorLecturas == null) {
            throw new IllegalArgumentException("Se requiere el publicador de lecturas en vivo");
        }
        this.repositorioMaquinas = repositorioMaquinas;
        this.repositorioDispositivos = repositorioDispositivos;
        this.repositorioLecturas = repositorioLecturas;
        this.publicadorLecturas = publicadorLecturas;
    }

    @Override
    public Resultado procesar(String codigoEnTopico, LecturaSensor lectura) {
        if (lectura == null) {
            throw new IllegalArgumentException("Se requiere la lectura del sensor");
        }
        if (!lectura.coincideConCodigoTopico(codigoEnTopico)) {
            return new Resultado(
                    Estado.RECHAZADA_TOPICO_INCONSISTENTE,
                    "El código del tópico (" + codigoEnTopico + ") no coincide con codigoMotor ("
                            + lectura.codigoMotor() + ")");
        }

        MaquinaMonitoreada maquina = repositorioMaquinas.buscarPorCodigoInterno(lectura.codigoMotor())
                .orElse(null);
        if (maquina == null) {
            return new Resultado(
                    Estado.RECHAZADA_MAQUINA_DESCONOCIDA,
                    "No existe una máquina registrada con código interno " + lectura.codigoMotor());
        }
        if (!maquina.puedeRecibirLecturas()) {
            return new Resultado(
                    Estado.RECHAZADA_MAQUINA_NO_OPERATIVA,
                    "La máquina " + maquina.codigoInterno() + " está en estado " + maquina.estado()
                            + " y no admite lecturas");
        }

        DispositivoIot dispositivo = repositorioDispositivos.buscarPorIdentificador(lectura.deviceId())
                .orElseGet(() -> repositorioDispositivos.registrarSiNoExiste(
                        maquina.id(),
                        lectura.deviceId(),
                        lectura.recibidoEn()));

        if (!dispositivo.perteneceAMaquina(maquina.id())) {
            return new Resultado(
                    Estado.RECHAZADA_DISPOSITIVO_INCONSISTENTE,
                    "El dispositivo " + lectura.deviceId() + " está asociado a otra máquina (id="
                            + dispositivo.maquinaId() + "), no a " + maquina.codigoInterno());
        }
        if (!dispositivo.puedeReportarLecturas()) {
            return new Resultado(
                    Estado.RECHAZADA_DISPOSITIVO_INACTIVO,
                    "El dispositivo " + lectura.deviceId() + " está inactivo y no puede registrar lecturas");
        }

        boolean fueraDeRango = maquina.evaluarFueraDeRango(lectura);
        var lecturaRegistrada = new LecturaRegistrada(maquina.id(), dispositivo.id(), lectura, fueraDeRango);

        if (!repositorioLecturas.guardarSiNoExiste(lecturaRegistrada)) {
            return new Resultado(
                    Estado.DUPLICADA,
                    "Lectura duplicada ignorada por idempotencia QoS 1 (" + lectura.claveIdempotencia() + ")");
        }

        repositorioDispositivos.registrarActividad(dispositivo.id(), lectura.recibidoEn());
        publicadorLecturas.publicar(lecturaRegistrada);

        String detalle = fueraDeRango
                ? "Lectura registrada fuera de rango según umbrales de " + maquina.codigoInterno()
                : "Lectura registrada";
        return new Resultado(Estado.ACEPTADA, detalle, fueraDeRango);
    }
}
