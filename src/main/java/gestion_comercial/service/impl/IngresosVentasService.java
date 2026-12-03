package gestion_comercial.service.impl;

import gestion_comercial.dto.response.IngresosVentasResponse;
import gestion_comercial.entity.EstadoPago;
import gestion_comercial.entity.Pedido;
import gestion_comercial.entity.PeriodoIngreso;
import gestion_comercial.repository.PedidoRepository;
import gestion_comercial.service.interfaces.IIngresosVentasService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;


@Service
@RequiredArgsConstructor
public class IngresosVentasService
        implements IIngresosVentasService {


    private final PedidoRepository pedidoRepository;


    @Override
    @Transactional(readOnly = true)
    public IngresosVentasResponse consultarIngresos(

            PeriodoIngreso periodo,

            LocalDate desde,

            LocalDate hasta
    ) {


        var rango = PeriodoReporte.resolver(periodo, desde, hasta);

        List<Pedido> ventasCobradas =
                pedidoRepository
                        .buscarIngresosPorPeriodo(
                                rango.inicio(),
                                rango.finExclusivo(),
                                EstadoPago.PAGADO,
                                VentasPeriodoService.ESTADOS_EXCLUIDOS
                        );


        long cantidadVentasCobradas =
                ventasCobradas.size();


        BigDecimal montoTotalIngresos =
                calcularMontoTotal(
                        ventasCobradas
                );


        return new IngresosVentasResponse(
                PeriodoIngreso.valueOf(rango.tipo().name()),
                rango.desde(),
                rango.hasta(),
                cantidadVentasCobradas,
                montoTotalIngresos
        );
    }


    private BigDecimal calcularMontoTotal(
            List<Pedido> pedidos
    ) {


        return pedidos
                .stream()

                .map(
                        pedido ->
                                pedido.getTotal() != null
                                        ? pedido.getTotal()
                                        : BigDecimal.ZERO
                )

                .reduce(
                        BigDecimal.ZERO,
                        BigDecimal::add
                );
    }
}