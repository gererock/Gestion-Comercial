package gestion_comercial.service.impl;

import gestion_comercial.entity.PeriodoComparacionVenta;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static gestion_comercial.entity.PeriodoComparacionVenta.*;
import static org.junit.jupiter.api.Assertions.*;

class PeriodoReporteTest {
    @Test
    void resuelveDiaSemanaYMesAlCruzarElAnio() {
        LocalDate hoy = LocalDate.of(2027, 1, 1);
        verificar(DIA, hoy, hoy, hoy.plusDays(1));
        verificar(SEMANA, hoy, LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 4));
        verificar(MES, hoy, hoy, LocalDate.of(2027, 2, 1));
    }

    @Test
    void rangoIncluyeElUltimoDiaYRespetaLaZonaDelComercio() {
        LocalDate fecha = LocalDate.of(2080, 2, 29);
        var rango = PeriodoReporte.resolver(RANGO, fecha, fecha, fecha.minusYears(1));
        assertEquals(LocalDateTime.of(2080, 2, 29, 0, 0), rango.inicio());
        assertEquals(LocalDateTime.of(2080, 3, 1, 0, 0), rango.finExclusivo());
        assertEquals("America/Argentina/Buenos_Aires", PeriodoReporte.ZONA.getId());
        assertThrows(IllegalArgumentException.class, () -> PeriodoReporte.resolver(RANGO, fecha, fecha.minusDays(1)));
    }

    private void verificar(PeriodoComparacionVenta tipo, LocalDate hoy, LocalDate inicio, LocalDate finExclusivo) {
        var periodo = PeriodoReporte.resolver(tipo, null, null, hoy);
        assertEquals(inicio.atStartOfDay(), periodo.inicio());
        assertEquals(finExclusivo.atStartOfDay(), periodo.finExclusivo());
    }
}
