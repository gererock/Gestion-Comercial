package gestion_comercial.service.impl;

import gestion_comercial.dto.response.ReporteGeneralResponse.Ventas;
import gestion_comercial.dto.response.VentasPeriodoResponse;
import gestion_comercial.entity.EstadoPago;
import gestion_comercial.entity.EstadoPedido;
import gestion_comercial.entity.PeriodoVenta;
import gestion_comercial.entity.TipoVenta;
import gestion_comercial.repository.PedidoRepository;
import gestion_comercial.service.interfaces.IVentasPeriodoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class VentasPeriodoService implements IVentasPeriodoService {
    static final List<EstadoPedido> ESTADOS_EXCLUIDOS =
            List.of(EstadoPedido.PENDIENTE_APROBACION, EstadoPedido.CANCELADO);

    private final PedidoRepository pedidoRepository;

    @Override
    @Transactional(readOnly = true)
    public VentasPeriodoResponse consultarVentasPorPeriodo(PeriodoVenta periodo) {
        if (periodo == null) {
            throw new IllegalArgumentException("El período es obligatorio");
        }
        var rango = PeriodoReporte.resolver(periodo, null, null);
        var ventas = resumir(rango);
        return new VentasPeriodoResponse(periodo, rango.desde(), rango.hasta(),
                ventas.cantidadVentasRealizadas(), ventas.montoTotalVendido(),
                ventas.cantidadVentasPagadas(), ventas.montoVentasPagadas());
    }

    Ventas resumir(PeriodoReporte periodo) {
        long cantidadOnline = 0, cantidadLocal = 0, pagadas = 0, entregadas = 0;
        BigDecimal online = BigDecimal.ZERO, local = BigDecimal.ZERO, montoPagado = BigDecimal.ZERO;
        for (var grupo : pedidoRepository.agruparVentasValidas(periodo.inicio(), periodo.finExclusivo(),
                ESTADOS_EXCLUIDOS)) {
            if (grupo.getTipoVenta() == TipoVenta.ONLINE) {
                cantidadOnline += grupo.getCantidad();
                online = online.add(grupo.getMonto());
            } else {
                cantidadLocal += grupo.getCantidad();
                local = local.add(grupo.getMonto());
            }
            if (grupo.getEstadoPago() == EstadoPago.PAGADO) {
                pagadas += grupo.getCantidad();
                montoPagado = montoPagado.add(grupo.getMonto());
            }
            if (grupo.getEstadoPedido() == EstadoPedido.ENTREGADO) {
                entregadas += grupo.getCantidad();
            }
        }
        BigDecimal total = online.add(local);
        return new Ventas(cantidadOnline + cantidadLocal, total, pagadas, montoPagado,
                total.subtract(montoPagado), cantidadOnline, online, cantidadLocal, local, entregadas);
    }
}
