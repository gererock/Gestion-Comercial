package gestion_comercial.service.impl;

import gestion_comercial.entity.Producto;
import gestion_comercial.exception.PedidoConfirmacionException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class DescuentoClienteCalculatorTest {
    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "100.01"})
    void rechazaPorcentajesFueraDeRango(String valor) {
        var producto = oferta("100.00", valor);
        assertThrows(PedidoConfirmacionException.class, () -> PrecioPedidoCalculator.calcularLinea(producto, 2));
    }

    @ParameterizedTest
    @CsvSource({"0.05,10.00,0.05", "1.01,50.00,0.51", "123.45,12.34,108.22", "1.01,100.00,0.00"})
    void redondeaLaUnidadAntesDeMultiplicar(String precio, String porcentaje, String unitario) {
        var producto = oferta(precio, porcentaje);
        assertEquals(new BigDecimal(unitario), PrecioPedidoCalculator.precioOfertaOnline(producto));
        assertEquals(new BigDecimal(unitario).multiply(BigDecimal.valueOf(3)),
                PrecioPedidoCalculator.calcularLinea(producto, 3).neto());
    }

    private Producto oferta(String precio, String porcentaje) {
        var producto = new Producto();
        producto.setPrecioVenta(new BigDecimal(precio));
        producto.setEnOferta(true);
        producto.setPorcentajeDescuentoOferta(new BigDecimal(porcentaje));
        return producto;
    }
}
