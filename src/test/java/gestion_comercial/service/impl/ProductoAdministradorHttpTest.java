package gestion_comercial.service.impl;

import gestion_comercial.dto.request.ProductoUpdateRequest;
import gestion_comercial.entity.EstadoProducto;
import gestion_comercial.entity.EstadoUsuario;
import gestion_comercial.entity.Usuario;
import gestion_comercial.repository.RolRepository;
import gestion_comercial.repository.UsuarioRepository;
import gestion_comercial.security.JwtService;
import gestion_comercial.support.TestDatabaseGuard;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "app.upload.productos-dir=target/etapa1-imagenes")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
class ProductoAdministradorHttpTest {
    private static final String PRODUCTOS = "/api/productos";
    private static final String PRODUCTO = """
            {"nombre":"Producto QA","precioVenta":150,"stockMinimo":2,
             "enOferta":false,"estado":"ACTIVO","publicadoOnline":true}
            """;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entidades;
    @Autowired UsuarioRepository usuarios;
    @Autowired RolRepository roles;
    @Autowired JwtService jwt;
    @Autowired ProductoService servicio;
    @Autowired PlatformTransactionManager transacciones;

    @Test
    @Transactional
    void creaSinGrupoYValidaCamposYAsignaciones() throws Exception {
        String admin = token("ADMINISTRADOR");
        send(post(PRODUCTOS), admin, PRODUCTO.replace("}", ",\"stockActual\":8}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.stockActual").value(8))
                .andExpect(jsonPath("$.idGrupoCatalogo").doesNotExist());
        for (String invalido : new String[]{"{}", PRODUCTO.replace("150", "-1"),
                PRODUCTO.replace("2,", "-2,"), PRODUCTO.replace("Producto QA", ""),
                PRODUCTO.replace("}", ",\"idGrupoCatalogo\":1}")}) {
            send(post(PRODUCTOS), admin, invalido).andExpect(status().isBadRequest());
        }
    }

    @Test
    @Transactional
    void conservaGrupoYReferenciasInactivasAlEditarYValidaEstado() throws Exception {
        String admin = token("ADMINISTRADOR");
        int id = crearProducto(admin);
        int grupo = jdbc.queryForObject("insert into grupos_catalogo(nombre_visible, activo) values (?, false) returning id_grupo_catalogo",
                Integer.class, "Grupo QA " + UUID.randomUUID());
        int categoria = crearClasificacion("/api/categorias", "id", admin);
        int marca = crearClasificacion("/api/marcas", "id_marca", admin);
        send(patch("/api/categorias/{id}/desactivar", categoria), admin, null).andExpect(status().isOk());
        send(patch("/api/marcas/{id}/desactivar", marca), admin, null).andExpect(status().isOk());
        entidades.flush();
        jdbc.update("update productos set id_grupo_catalogo=?, id_categoria=?, id_marca=?, stock_actual=8 where id_producto=?",
                grupo, categoria, marca, id);
        entidades.clear();

        String cambios = PRODUCTO.replace("150", "220").replace("}",
                ",\"idCategoria\":" + categoria + ",\"idMarca\":" + marca + "}");
        String ruta = PRODUCTOS + "/" + id;
        send(put(ruta), admin, cambios.replace("ACTIVO", "PAUSADO")).andExpect(status().isOk())
                .andExpect(jsonPath("$.idGrupoCatalogo").value(grupo))
                .andExpect(jsonPath("$.idCategoria").value(categoria)).andExpect(jsonPath("$.idMarca").value(marca))
                .andExpect(jsonPath("$.stockActual").value(8)).andExpect(jsonPath("$.precioVenta").value(220));
        send(get("/api/public/catalogo/productos/{id}", id), null, null).andExpect(status().isNotFound());
        send(patch(ruta + "/discontinuar"), admin, null).andExpect(status().isOk());
        send(put(ruta), admin, cambios.replace("ACTIVO", "PAUSADO")).andExpect(status().isBadRequest());
        send(patch(ruta + "/pausar"), admin, null).andExpect(status().isBadRequest());
        send(put(ruta), admin, cambios.replace("}", ",\"idGrupoCatalogo\":" + grupo + "}"))
                .andExpect(status().isBadRequest());
        send(put(ruta), admin, cambios.replace("}", ",\"stockActual\":1}")).andExpect(status().isBadRequest());
        send(put(ruta), admin, cambios.replace("}", ",\"idGrupoCatalogo\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.idGrupoCatalogo").value(grupo));
        send(post(PRODUCTOS), admin, PRODUCTO.replace("}", ",\"idCategoria\":" + categoria + "}"))
                .andExpect(status().isBadRequest());
        send(post(PRODUCTOS), admin, PRODUCTO.replace("}", ",\"idMarca\":" + marca + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void categorizaYBuscaConValidacionDeDuplicados() throws Exception {
        String admin = token("ADMINISTRADOR");
        for (String ruta : new String[]{"/api/categorias", "/api/marcas"}) {
            int id = crearClasificacion(ruta, ruta.endsWith("marcas") ? "id_marca" : "id", admin);
            String nuevo = "Clasificacion QA " + UUID.randomUUID();
            String body = "{\"nombre\":\"" + nuevo + "\"}";
            send(put(ruta + "/{id}", id), admin, body).andExpect(status().isOk());
            send(post(ruta), admin, body).andExpect(status().isConflict());
            send(post(ruta), admin, "{\"nombre\":\" \"}").andExpect(status().isBadRequest());
            send(patch(ruta + "/{id}/desactivar", id), admin, null).andExpect(status().isOk());
            send(get(ruta).param("nombre", nuevo).param("activa", "false"), admin, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].nombre").value(nuevo));
            send(patch(ruta + "/{id}/activar", id), admin, null).andExpect(status().isOk());
        }
    }

    @Test
    @Transactional
    void imagenesConUnaPrincipalYPertenenciaAlProducto() throws Exception {
        String admin = token("ADMINISTRADOR");
        String ruta = PRODUCTOS + "/" + crearProducto(admin) + "/imagenes";
        String otro = PRODUCTOS + "/" + crearProducto(admin) + "/imagenes";
        send(get(ruta), admin, null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        int primera = cargarImagen(ruta, admin, true);
        int segunda = cargarImagen(ruta, admin, false);
        try {
            send(put(ruta + "/{id}/orden", primera), admin, "{\"orden\":4}").andExpect(status().isOk());
            send(patch(ruta + "/{id}/principal", segunda), admin, null).andExpect(status().isOk());
            send(get(ruta), admin, null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].idImagen").value(segunda))
                    .andExpect(jsonPath("$[0].principal").value(true))
                    .andExpect(jsonPath("$[1].principal").value(false));
            send(delete(otro + "/{id}", primera), admin, null).andExpect(status().isNotFound());
            send(patch(otro + "/{id}/principal", primera), admin, null).andExpect(status().isNotFound());
            send(put(otro + "/{id}/orden", primera), admin, "{\"orden\":4}").andExpect(status().isNotFound());
        } finally {
            send(delete(ruta + "/{id}", primera), admin, null).andExpect(status().isNoContent());
            send(delete(ruta + "/{id}", segunda), admin, null).andExpect(status().isNoContent());
        }
    }

    @Test
    @Transactional
    void permisosYApiDeGruposRetirada() throws Exception {
        String admin = token("ADMINISTRADOR");
        String vendedor = token("VENDEDOR");
        String cliente = token("CLIENTE");
        for (String ruta : new String[]{PRODUCTOS, "/api/categorias", "/api/marcas"}) {
            send(get(ruta), vendedor, null).andExpect(status().isOk());
            send(get(ruta), cliente, null).andExpect(status().isForbidden());
            send(post(ruta), vendedor, PRODUCTO).andExpect(status().isForbidden());
            send(post(ruta), null, PRODUCTO).andExpect(status().isUnauthorized());
        }
        String imagenes = PRODUCTOS + "/" + crearProducto(admin) + "/imagenes";
        send(get(imagenes), vendedor, null).andExpect(status().isForbidden());
        send(post(imagenes), vendedor, null).andExpect(status().isForbidden());
        send(delete(imagenes + "/1"), cliente, null).andExpect(status().isForbidden());
        send(get("/api/public/catalogo"), null, null).andExpect(status().isOk());
        String grupos = "/api/grupos-catalogo";
        send(get(grupos), admin, null).andExpect(status().isForbidden());
        send(post(grupos), admin, "{\"nombreVisible\":\"Grupo QA\"}").andExpect(status().isForbidden());
        send(get(grupos), null, null).andExpect(status().isUnauthorized());
    }

    @Test
    void edicionEnEsperaConservaElStockConfirmadoPorOtraTransaccion() throws Exception {
        int id = jdbc.queryForObject("insert into productos(nombre, precio_venta, stock_actual) values (?, 150, 8) returning id_producto",
                Integer.class, "Producto concurrente " + UUID.randomUUID());
        var cambio = new ProductoUpdateRequest("Producto editado", null, null, null, null, null,
                new BigDecimal("220"), null, 2, null, null, false, null, EstadoProducto.ACTIVO, true);
        var stockBloqueado = new CountDownLatch(1);
        var liberarStock = new CountDownLatch(1);
        var edicionIniciada = new CountDownLatch(1);
        try (var procesos = Executors.newFixedThreadPool(2)) {
            var escritor = procesos.submit(() -> new TransactionTemplate(transacciones).executeWithoutResult(status -> {
                jdbc.update("update productos set stock_actual=5 where id_producto=?", id);
                stockBloqueado.countDown();
                esperar(liberarStock);
            }));
            try {
                esperar(stockBloqueado);
                var editor = procesos.submit(() -> {
                    edicionIniciada.countDown();
                    return servicio.modificar(id, cambio);
                });
                esperar(edicionIniciada);
                assertThrows(TimeoutException.class, () -> editor.get(400, TimeUnit.MILLISECONDS));
                liberarStock.countDown();
                escritor.get(5, TimeUnit.SECONDS);
                assertEquals(5, editor.get(5, TimeUnit.SECONDS).stockActual());
                assertEquals(5, jdbc.queryForObject("select stock_actual from productos where id_producto=?", Integer.class, id));
            } finally {
                liberarStock.countDown();
            }
        } finally {
            jdbc.update("delete from productos where id_producto=?", id);
        }
    }

    private static void esperar(CountDownLatch pausa) {
        try {
            assertTrue(pausa.await(5, TimeUnit.SECONDS), "La segunda transacción no alcanzó el punto de sincronización");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private int crearProducto(String admin) throws Exception {
        return id(send(post(PRODUCTOS), admin, PRODUCTO), "idProducto");
    }

    private int crearClasificacion(String ruta, String clave, String admin) throws Exception {
        return id(send(post(ruta), admin, "{\"nombre\":\"Clasificacion QA " + UUID.randomUUID() + "\"}"), clave);
    }

    private int cargarImagen(String ruta, String admin, boolean principal) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return id(send(multipart(ruta).file(new MockMultipartFile("archivo", "qa.png", "image/png", bytes.toByteArray()))
                .param("principal", Boolean.toString(principal)), admin, null), "idImagen");
    }

    private int id(ResultActions result, String clave) throws Exception {
        return json.readTree(result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path(clave).asInt();
    }

    private ResultActions send(AbstractMockHttpServletRequestBuilder<?> request, String token, String body) throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType("application/json").content(body);
        return mvc.perform(request);
    }

    private String token(String rol) {
        Usuario usuario = new Usuario();
        usuario.setNombre("QA");
        usuario.setApellido("Productos");
        usuario.setEmail(UUID.randomUUID() + "@example.test");
        usuario.setEstado(EstadoUsuario.ACTIVO);
        usuario.setFechaAlta(LocalDateTime.now());
        usuario.setPasswordHash("uso-exclusivo-token-de-prueba");
        usuario.setRol(roles.findByNombre(rol).orElseThrow());
        return jwt.generateToken(usuarios.saveAndFlush(usuario));
    }
}
