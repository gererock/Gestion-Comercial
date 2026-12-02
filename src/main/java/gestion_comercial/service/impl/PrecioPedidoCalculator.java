package gestion_comercial.service.impl;
import gestion_comercial.entity.Producto;
import gestion_comercial.exception.PedidoConfirmacionException;
import java.math.BigDecimal;
import java.math.RoundingMode;
/** Cálculo compartido por confirmación online y venta local. */
public final class PrecioPedidoCalculator {
 private PrecioPedidoCalculator() {}
 private static final BigDecimal CIEN = new BigDecimal("100");
 private static final BigDecimal MAX_IMPORTE = new BigDecimal("9999999999.99");
    public static Linea calcularLinea(Producto producto, int cantidad) {

        BigDecimal precio = producto.getPrecioVenta();

        if (precio == null
                || precio.compareTo(BigDecimal.ZERO) <= 0) {
            throw new PedidoConfirmacionException(
                    "El precio del producto no es válido."
            );
        }

        BigDecimal bruto = dinero(
                precio.multiply(BigDecimal.valueOf(cantidad))
        );

        BigDecimal oferta = BigDecimal.ZERO;
        BigDecimal mayorista = BigDecimal.ZERO;

        // En la venta local, la oferta tiene prioridad sobre el descuento mayorista.
        if (Boolean.TRUE.equals(producto.getEnOferta())) {

            oferta = descuento(bruto, producto.getPorcentajeDescuentoOferta());

        } else if (producto.getCantidadMinimaMayorista() != null
                && producto.getPorcentajeDescuentoMayorista() != null
                && cantidad >= producto.getCantidadMinimaMayorista()) {

            mayorista = descuento(
                    bruto,
                    producto.getPorcentajeDescuentoMayorista()
            );
        }

        BigDecimal neto = dinero(
                bruto.subtract(oferta).subtract(mayorista)
        );

        validarImporte(bruto);
        validarImporte(neto);

        return new Linea(
                producto, cantidad, bruto, oferta, mayorista, neto
        );
    }

    static BigDecimal precioOfertaOnline(Producto producto) {
        BigDecimal porcentaje = producto.getPorcentajeDescuentoOferta();
        if (!Boolean.TRUE.equals(producto.getEnOferta()) || porcentaje == null) {
            return null;
        }
        validarPorcentajeDescuento(porcentaje);
        return producto.getPrecioVenta().multiply(CIEN.subtract(porcentaje))
                .divide(CIEN, 2, RoundingMode.HALF_UP);
    }

    static Linea calcularLineaOnline(Producto producto, int cantidad) {
        BigDecimal precioBase = producto.getPrecioVenta();
        if (precioBase == null || precioBase.signum() <= 0) {
            throw new PedidoConfirmacionException("El precio del producto no es válido.");
        }
        BigDecimal precioOferta = precioOfertaOnline(producto);
        BigDecimal unidades = BigDecimal.valueOf(cantidad);
        BigDecimal bruto = dinero(precioBase.multiply(unidades));
        BigDecimal neto = precioOferta == null ? bruto : dinero(precioOferta.multiply(unidades));
        validarImporte(bruto);
        validarImporte(neto);
        return new Linea(producto, cantidad, bruto, bruto.subtract(neto), BigDecimal.ZERO, neto);
    }

    /** Descuento global sobre el neto de productos en venta local. */
    public static BigDecimal calcularDescuentoCliente(BigDecimal netoProductos, BigDecimal porcentaje) {
        BigDecimal valor = porcentaje == null ? BigDecimal.ZERO : porcentaje;
        if (valor.compareTo(BigDecimal.ZERO) < 0 || valor.compareTo(CIEN) > 0) {
            throw new PedidoConfirmacionException("El descuento del cliente no es válido.");
        }
        return dinero(netoProductos.multiply(valor).divide(CIEN, 6, RoundingMode.HALF_UP));
    }

    private static BigDecimal descuento(BigDecimal monto, BigDecimal porcentaje) {
        validarPorcentajeDescuento(porcentaje);
        return dinero(monto.multiply(porcentaje).divide(CIEN, 6, RoundingMode.HALF_UP));
    }

    private static void validarPorcentajeDescuento(BigDecimal porcentaje) {

        if (porcentaje == null
                || porcentaje.compareTo(BigDecimal.ZERO) < 0
                || porcentaje.compareTo(CIEN) > 0) {
            throw new PedidoConfirmacionException(
                    "El descuento configurado no es válido."
            );
        }

    }

    private static BigDecimal dinero(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    public static void validarImporte(BigDecimal importe) {
        if (importe.compareTo(BigDecimal.ZERO) < 0
                || importe.compareTo(MAX_IMPORTE) > 0) {
            throw new PedidoConfirmacionException(
                    "El importe del pedido supera los límites permitidos."
            );
        }
    }

    public record Linea(
            Producto producto,
            int cantidad,
            BigDecimal bruto,
            BigDecimal oferta,
            BigDecimal mayorista,
            BigDecimal neto
    ) {
    }
}
