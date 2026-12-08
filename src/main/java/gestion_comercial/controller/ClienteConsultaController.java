package gestion_comercial.controller;

import gestion_comercial.dto.response.ClienteConsultaResponse;

import gestion_comercial.service.interfaces.IClienteConsultaService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.core.Authentication;


@RestController
@RequestMapping(
        "/api/vendedor/clientes"
)
@PreAuthorize(
        "hasAnyRole('VENDEDOR', 'ADMINISTRADOR')"
)
@RequiredArgsConstructor
public class ClienteConsultaController {


    private final IClienteConsultaService
            clienteConsultaService;

    @GetMapping
    public ResponseEntity<List<?>> listar(@RequestParam(required = false) String busqueda,
                                         @RequestParam(required = false) Boolean estado, Authentication auth) {
        var clientes = clienteConsultaService.listar(busqueda);
        if (estado != null) {
            clientes = clientes.stream().filter(cliente -> estado.equals(cliente.estado())).toList();
        }
        return ResponseEntity.ok(esAdministrador(auth) ? clientes : clientes.stream().map(ClienteVendedor::desde).toList());
    }

    @GetMapping("/{idCliente}")
    public ResponseEntity<?> buscarPorId(@PathVariable Integer idCliente, Authentication auth) {
        var cliente = clienteConsultaService.buscarPorId(idCliente);
        return ResponseEntity.ok(esAdministrador(auth) ? cliente : ClienteVendedor.desde(cliente));
    }

    private boolean esAdministrador(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(autoridad -> "ROLE_ADMINISTRADOR".equals(autoridad.getAuthority()));
    }

    private record ClienteVendedor(Integer idCliente, String nombre, String apellido, String dni,
                                   String telefono, String correo, Boolean estado) {
        private static ClienteVendedor desde(ClienteConsultaResponse cliente) {
            return new ClienteVendedor(cliente.idCliente(), cliente.nombre(), cliente.apellido(), cliente.dni(),
                    cliente.telefono(), cliente.correo(), cliente.estado());
        }
    }
}
