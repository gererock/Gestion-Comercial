package gestion_comercial.dto.response;

import gestion_comercial.entity.PeriodoComparacionVenta;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReporteGeneralResponse(
        PeriodoComparacionVenta periodo, LocalDate fechaDesde, LocalDate fechaHasta,
        Ventas ventas, Situacion situacion
) {
    public record Ventas(long cantidadVentasRealizadas, BigDecimal montoTotalVendido,
                         long cantidadVentasPagadas, BigDecimal montoVentasPagadas,
                         BigDecimal montoVentasPendientes, long cantidadVentasOnline, BigDecimal montoOnline,
                         long cantidadVentasLocales, BigDecimal montoLocal, long operacionesEntregadas) {
    }

    public record Situacion(long pedidosPendientesAprobacion, long pedidosOnlineEnCurso,
                            long productosBajoStock, long productosSinStock, long productosLimiteMinimo) {
    }
}
