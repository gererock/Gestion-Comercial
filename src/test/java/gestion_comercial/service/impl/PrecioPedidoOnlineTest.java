package gestion_comercial.service.impl;

import gestion_comercial.entity.Producto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PrecioPedidoOnlineTest {

    @Test
    void laCompraOnlineIgnoraMayoristaYLaVentaLocalLoSigueAplicando() {
        var producto = new Producto();
        producto.setPrecioVenta(new BigDecimal("100.00"));
        producto.setCantidadMinimaMayorista(2);
        producto.setPorcentajeDescuentoMayorista(new BigDecimal("30"));

        var online = PrecioPedidoCalculator.calcularLineaOnline(producto, 2);
        assertEquals(new BigDecimal("200.00"), online.neto());
        assertEquals(0, online.mayorista().signum());
        assertEquals(new BigDecimal("140.00"), PrecioPedidoCalculator.calcularLinea(producto, 2).neto());
    }

    @Test
    void laOfertaOnlineUsaElMismoPrecioUnitarioQueElCatalogoAntesDeMultiplicar() {
        var producto = new Producto();
        producto.setPrecioVenta(new BigDecimal("1.01"));
        producto.setEnOferta(true);
        producto.setPorcentajeDescuentoOferta(new BigDecimal("50"));
        producto.setCantidadMinimaMayorista(2);
        producto.setPorcentajeDescuentoMayorista(new BigDecimal("70"));

        assertEquals(new BigDecimal("0.51"), PrecioPedidoCalculator.precioOfertaOnline(producto));
        var online = PrecioPedidoCalculator.calcularLineaOnline(producto, 3);
        assertEquals(new BigDecimal("1.53"), online.neto());
        assertEquals(new BigDecimal("1.50"), online.oferta());
        assertEquals(0, online.mayorista().signum());
        assertEquals(new BigDecimal("1.51"), PrecioPedidoCalculator.calcularLinea(producto, 3).neto());
    }
}

