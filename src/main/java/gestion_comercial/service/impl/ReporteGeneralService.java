package gestion_comercial.service.impl;

import gestion_comercial.dto.response.ReporteGeneralResponse;
import gestion_comercial.dto.response.ReporteGeneralResponse.Situacion;
import gestion_comercial.entity.EstadoPedido;
import gestion_comercial.entity.EstadoProducto;
import gestion_comercial.entity.PeriodoComparacionVenta;
import gestion_comercial.entity.TipoVenta;
import gestion_comercial.repository.PedidoRepository;
import gestion_comercial.repository.ProductoRepository;

import java.time.LocalDate;
import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReporteGeneralService {
    private static final List<EstadoPedido> EN_CURSO = List.of(
            EstadoPedido.CONFIRMADO, EstadoPedido.EN_PREPARACION, EstadoPedido.LISTO_PARA_RETIRAR,
            EstadoPedido.LISTO_PARA_ENVIAR, EstadoPedido.ENVIADO);

    private final VentasPeriodoService ventasPeriodo;
    private final PedidoRepository pedidos;
    private final ProductoRepository productos;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReporteGeneralResponse consultar(PeriodoComparacionVenta periodo, LocalDate desde, LocalDate hasta) {
        var rango = PeriodoReporte.resolver(periodo, desde, hasta);
        var ventas = ventasPeriodo.resumir(rango);
        var stock = productos.contarSituacionStock(EstadoProducto.ACTIVO);
        var situacion = new Situacion(
                pedidos.countByTipoVentaAndEstadoPedido(TipoVenta.ONLINE, EstadoPedido.PENDIENTE_APROBACION),
                pedidos.countByTipoVentaAndEstadoPedidoIn(TipoVenta.ONLINE, EN_CURSO),
                stock.getBajoStock(), stock.getSinStock(), stock.getLimiteMinimo());
        return new ReporteGeneralResponse(rango.tipo(), rango.desde(), rango.hasta(), ventas, situacion);
    }
}
