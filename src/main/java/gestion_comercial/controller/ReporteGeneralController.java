package gestion_comercial.controller;

import gestion_comercial.dto.response.ReporteGeneralResponse;
import gestion_comercial.entity.PeriodoComparacionVenta;
import gestion_comercial.service.impl.ReporteGeneralService;

import java.time.LocalDate;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/reporte-general")
@PreAuthorize("hasRole('ADMINISTRADOR')")
@RequiredArgsConstructor
public class ReporteGeneralController {
    private final ReporteGeneralService reporte;

    @GetMapping
    public ReporteGeneralResponse consultar(
            @RequestParam(required = false) PeriodoComparacionVenta periodo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return reporte.consultar(periodo, desde, hasta);
    }
}
