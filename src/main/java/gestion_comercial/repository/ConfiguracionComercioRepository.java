package gestion_comercial.repository;

import gestion_comercial.entity.ConfiguracionComercio;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;


public interface ConfiguracionComercioRepository
        extends JpaRepository<ConfiguracionComercio, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ConfiguracionComercio> findTopByOrderByIdConfiguracionAsc();

    Optional<ConfiguracionComercio>
    findFirstByOrderByIdConfiguracionAsc();
}