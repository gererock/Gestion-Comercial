package gestion_comercial.repository;

import gestion_comercial.entity.MedioPago;

import org.springframework.data.jpa.repository.JpaRepository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;


public interface MedioPagoRepository
        extends JpaRepository<MedioPago, Integer> {


    // Serializa escrituras administrativas aunque la tabla esté vacía.
    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(37234, 59)", nativeQuery = true)
    int bloquearAdministracion();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MedioPago m where m.idMedioPago = :id")
    Optional<MedioPago> buscarParaModificar(Integer id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select m from MedioPago m where m.idMedioPago = :id and m.activo = true")
    Optional<MedioPago> buscarActivoParaConfirmar(Integer id);

    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM pedidos WHERE id_medio_pago = :id)
                OR EXISTS (SELECT 1 FROM gastos WHERE id_medio_pago = :id)
            """, nativeQuery = true)
    boolean tieneOperacionesHistoricas(Integer id);

    boolean existsByNombreIgnoreCase(
            String nombre
    );


    boolean existsByNombreIgnoreCaseAndIdMedioPagoNot(
            String nombre,
            Integer idMedioPago
    );


    List<MedioPago> findAllByOrderByNombreAsc();


    List<MedioPago>
    findByNombreContainingIgnoreCaseOrderByNombreAsc(
            String nombre
    );


    List<MedioPago>
    findByActivoOrderByNombreAsc(
            Boolean activo
    );


    List<MedioPago>
    findByNombreContainingIgnoreCaseAndActivoOrderByNombreAsc(
            String nombre,
            Boolean activo
    );


    // =========================================
    // CHECKOUT - US11
    // =========================================

    Optional<MedioPago>
    findByIdMedioPagoAndActivoTrue(
            Integer idMedioPago
    );
}