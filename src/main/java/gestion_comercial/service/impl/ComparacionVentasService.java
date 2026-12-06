package gestion_comercial.service.impl;

import gestion_comercial.dto.response.ComparacionVentasResponse;
import gestion_comercial.entity.PeriodoComparacionVenta;
import gestion_comercial.service.interfaces.IComparacionVentasService;

import java.time.LocalDate;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ComparacionVentasService implements IComparacionVentasService {
    private final VentasPeriodoService ventasPeriodo;

    @Override
    @Transactional(readOnly = true)
    public ComparacionVentasResponse compararVentas(PeriodoComparacionVenta periodo, LocalDate desde, LocalDate hasta) {
        var rango = PeriodoReporte.resolver(periodo, desde, hasta);
        var ventas = ventasPeriodo.resumir(rango);
        return new ComparacionVentasResponse(rango.tipo(), rango.desde(), rango.hasta(),
                ventas.cantidadVentasOnline(), ventas.montoOnline(),
                ventas.cantidadVentasLocales(), ventas.montoLocal());
    }
}
