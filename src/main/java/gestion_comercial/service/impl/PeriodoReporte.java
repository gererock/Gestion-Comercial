package gestion_comercial.service.impl;

import gestion_comercial.entity.PeriodoComparacionVenta;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static java.time.DayOfWeek.MONDAY;
import static java.time.temporal.TemporalAdjusters.previousOrSame;

record PeriodoReporte(PeriodoComparacionVenta tipo, LocalDate desde, LocalDate hasta) {
    static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");

    static PeriodoReporte resolver(Enum<?> periodo, LocalDate desde, LocalDate hasta) {
        return resolver(periodo, desde, hasta, LocalDate.now(ZONA));
    }

    static PeriodoReporte resolver(Enum<?> periodo, LocalDate desde, LocalDate hasta, LocalDate hoy) {
        var tipo = periodo != null ? PeriodoComparacionVenta.valueOf(periodo.name())
                : desde != null || hasta != null ? PeriodoComparacionVenta.RANGO : PeriodoComparacionVenta.DIA;
        if (tipo == PeriodoComparacionVenta.RANGO) {
            if (desde == null || hasta == null) {
                throw new IllegalArgumentException("Para consultar un rango debe indicar fecha desde y fecha hasta");
            }
            if (desde.isAfter(hasta)) {
                throw new IllegalArgumentException("La fecha desde no puede ser posterior a la fecha hasta");
            }
            if (LocalDate.MAX.equals(hasta)) {
                throw new IllegalArgumentException("La fecha hasta está fuera del rango permitido");
            }
            return new PeriodoReporte(tipo, desde, hasta);
        }
        if (desde != null || hasta != null) {
            throw new IllegalArgumentException("Las fechas desde y hasta solo pueden utilizarse con el período RANGO");
        }
        return switch (tipo) {
            case DIA -> new PeriodoReporte(tipo, hoy, hoy);
            case SEMANA -> {
                LocalDate lunes = hoy.with(previousOrSame(MONDAY));
                yield new PeriodoReporte(tipo, lunes, lunes.plusDays(6));
            }
            case MES -> new PeriodoReporte(tipo, hoy.withDayOfMonth(1), hoy.withDayOfMonth(hoy.lengthOfMonth()));
            case RANGO -> throw new IllegalStateException("El rango requiere fechas");
        };
    }

    LocalDateTime inicio() {
        return desde.atStartOfDay();
    }

    LocalDateTime finExclusivo() {
        return hasta.plusDays(1).atStartOfDay();
    }
}
