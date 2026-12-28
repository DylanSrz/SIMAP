package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.DispositivoIot;

import java.time.Instant;
import java.util.Optional;

public interface RepositorioDispositivosIot {

    Optional<DispositivoIot> buscarPorIdentificador(String identificadorDispositivo);

    DispositivoIot registrarSiNoExiste(long maquinaId, String identificadorDispositivo, Instant conectadoEn);

    void registrarActividad(long dispositivoId, Instant conectadoEn);
}
