package gestion_comercial.dto.response;

import gestion_comercial.entity.Producto;
import gestion_comercial.service.impl.PrecioPedidoCalculator;

import java.math.BigDecimal;

public record ProductoVentaLocalResponse(
        Integer idProducto,
        String nombre,
        Integer stockActual,
        BigDecimal precioVenta,
        BigDecimal precioEfectivo
) {
    public static ProductoVentaLocalResponse de(Producto producto) {
        BigDecimal oferta = PrecioPedidoCalculator.precioOfertaOnline(producto);
        return new ProductoVentaLocalResponse(producto.getIdProducto(), producto.getNombre(),
                producto.getStockActual(), producto.getPrecioVenta(),
                oferta == null ? producto.getPrecioVenta() : oferta);
    }
}
