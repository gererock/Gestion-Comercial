package gestion_comercial.dto.response;

import gestion_comercial.entity.EstadoReservaStock;

import java.math.BigDecimal;

public record PedidoDetalleProductoResponse(
        Integer idProducto,
        String nombre,
        Integer cantidad,
        BigDecimal precioUnitario,
        BigDecimal descuentoAplicado,
        BigDecimal subtotal,
        Integer stockDisponible,
        Integer cantidadReserva,
        EstadoReservaStock estadoReserva,
        Boolean stockSuficiente
) {
}
