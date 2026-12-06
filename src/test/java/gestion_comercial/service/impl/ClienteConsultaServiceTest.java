package gestion_comercial.service.impl;

import gestion_comercial.repository.ClienteRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClienteConsultaServiceTest {
    private final ClienteRepository repositorio = mock(ClienteRepository.class);
    private final ClienteConsultaService servicio = new ClienteConsultaService(repositorio);

    @Test
    void devuelveUnaListaVaciaCuandoNoHayClientesRegistrados() {
        when(repositorio.findAllByOrderByNombreAscApellidoAsc()).thenReturn(List.of());

        assertEquals(List.of(), servicio.listar(null));
        verify(repositorio).findAllByOrderByNombreAscApellidoAsc();
    }

    @Test
    void normalizaEspaciosYConservaLaValidacionDelBuscador() {
        when(repositorio.buscarClientes("Ana Paz")).thenReturn(List.of());

        assertEquals(List.of(), servicio.listar(" Ana   Paz "));
        verify(repositorio).buscarClientes("Ana Paz");
        assertThrows(IllegalArgumentException.class, () -> servicio.listar("   "));
        assertThrows(IllegalArgumentException.class, () -> servicio.listar("!!!"));
    }
}
