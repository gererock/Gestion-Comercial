(() => {

    "use strict";


    const API_PRODUCTOS =
        "/api/productos";

    const API_CATEGORIAS =
        "/api/categorias";

    const API_MARCAS =
        "/api/marcas";


    document.addEventListener(
        "DOMContentLoaded",
        iniciar
    );


    // =====================================
    // ELEMENTOS
    // =====================================

    const nombreUsuario =
        document.getElementById(
            "nombreUsuario"
        );


    const btnCerrarSesion =
        document.getElementById(
            "btnCerrarSesion"
        );


    const btnVolverPanel =
        document.getElementById(
            "btnVolverPanel"
        );


    const formFiltros =
        document.getElementById(
            "formFiltros"
        );


    const idProducto =
        document.getElementById(
            "idProducto"
        );


    const nombre =
        document.getElementById(
            "nombre"
        );


    const categoria =
        document.getElementById(
            "categoria"
        );


    const marca =
        document.getElementById(
            "marca"
        );


    const estado =
        document.getElementById(
            "estado"
        );


    const stock =
        document.getElementById(
            "stock"
        );


    const btnLimpiar =
        document.getElementById(
            "btnLimpiar"
        );


    const productosBody =
        document.getElementById(
            "productosBody"
        );


    const contenedorTabla =
        document.getElementById(
            "contenedorTabla"
        );


    const estadoVacio =
        document.getElementById(
            "estadoVacio"
        );


    const cantidadResultados =
        document.getElementById(
            "cantidadResultados"
        );


    const mensaje =
        document.getElementById(
            "mensaje"
        );


    async function iniciar() {

        if (
            !Auth.requerirRol(
                "VENDEDOR",
                "ADMINISTRADOR"
            )
        ) {

            return;
        }


        configurarUsuario();

        configurarEventos();


        try {

            const cargas = [cargarCategorias()];
            if (esAdministrador()) {
                document.getElementById("filtroMarca").classList.remove("oculto");
                cargas.push(cargarMarcas());
                stock.add(new Option("Sin stock", "SIN_STOCK"));
                stock.add(new Option("Límite mínimo", "LIMITE_MINIMO"));
                if (new URLSearchParams(location.search).get("stock") === "bajo") stock.value = "bajo";
            }
            await Promise.all(cargas);
            const filtros = new URLSearchParams(location.search);
            for (const campo of [idProducto, nombre, categoria, marca, estado, stock]) {
                if (filtros.has(campo.id)) campo.value = filtros.get(campo.id);
            }


            await consultarProductos();


        } catch (error) {

            console.error(
                error
            );


            mostrarMensaje(
                error.message ||
                "No se pudo cargar la consulta de productos."
            );
        }
    }


    function esAdministrador() {
        return Auth.obtenerRol() === "ADMINISTRADOR";
    }

    function configurarUsuario() {

        const usuario =
            Auth.obtenerUsuario();

        const rol =
            Auth.obtenerRol();


        if (usuario) {

            nombreUsuario.textContent =
                usuario.nombre
                ||
                usuario.email
                ||
                "Usuario";
        }


        if (
            rol === "ADMINISTRADOR"
        ) {

            btnVolverPanel.href =
                "/admin/index.html";


        } else {

            btnVolverPanel.href =
                "/vendedor/index.html";
        }
    }


    function configurarEventos() {

        btnCerrarSesion.addEventListener(
            "click",
            Auth.cerrarSesion
        );


        formFiltros.addEventListener(
            "submit",
            buscar
        );


        btnLimpiar.addEventListener(
            "click",
            limpiarFiltros
        );


    }


    // =====================================
    // CATEGORÍAS
    // =====================================

    async function cargarCategorias() {

        const response =
            await Auth.fetchAutenticado(
                API_CATEGORIAS
            );


        if (!response) {
            return;
        }


        if (!response.ok) {

            throw new Error(
                await obtenerMensajeError(
                    response
                )
            );
        }


        const categorias =
            await response.json();


        categorias
            .sort(
                (a, b) =>
                    a.nombre.localeCompare(
                        b.nombre,
                        "es"
                    )
            )
            .forEach(
                item => {

                    const option =
                        document.createElement(
                            "option"
                        );


                    option.value =
                        item.id;


                    option.textContent =
                        item.activa
                            ? item.nombre
                            : `${item.nombre} (inactiva)`;


                    categoria.appendChild(
                        option
                    );
                }
            );
    }


    // =====================================
    // MARCAS
    // =====================================

    async function cargarMarcas() {

        const response =
            await Auth.fetchAutenticado(
                API_MARCAS
            );


        if (!response) {
            return;
        }


        if (!response.ok) {

            throw new Error(
                await obtenerMensajeError(
                    response
                )
            );
        }


        const marcas =
            await response.json();


        marcas
            .sort(
                (a, b) =>
                    a.nombre.localeCompare(
                        b.nombre,
                        "es"
                    )
            )
            .forEach(
                item => {

                    const option =
                        document.createElement(
                            "option"
                        );


                    option.value =
                        item.id_marca;


                    option.textContent =
                        item.activa
                            ? item.nombre
                            : `${item.nombre} (inactiva)`;


                    marca.appendChild(
                        option
                    );
                }
            );
    }


    // =====================================
    // BUSCAR
    // =====================================

    async function buscar(
        event
    ) {

        event.preventDefault();


        ocultarMensaje();


        const error =
            validarFiltros();


        if (error) {

            mostrarMensaje(
                error
            );

            return;
        }


        await consultarProductos(true);
    }


    function validarFiltros() {

        const id =
            idProducto.value.trim();


        if (
            id !== ""
            &&
            !/^\d+$/.test(
                id
            )
        ) {

            return "El ID debe ser un número entero mayor a cero.";
        }


        if (
            id !== ""
            &&
            (Number(id) <= 0 || Number(id) > 2147483647)
        ) {

            return "El ID debe ser un número entero mayor a cero.";
        }


        if (
            nombre.value !== ""
            &&
            nombre.value.trim() === ""
        ) {

            return "El nombre de búsqueda no puede contener solo espacios.";
        }


        const nombreLimpio =
            nombre.value.trim();


        if (
            nombreLimpio !== ""
            &&
            !/\p{L}/u.test(
                nombreLimpio
            )
        ) {

            return "El nombre de búsqueda debe contener al menos una letra.";
        }


        return null;
    }


    let versionConsultaProductos = 0;

    async function consultarProductos(desplazar = false) {
        const version = ++versionConsultaProductos;
        const consulta = construirParametros().toString();
        const url = consulta ? API_PRODUCTOS + "?" + consulta : API_PRODUCTOS;
        try {
            const response = await Auth.fetchAutenticado(url);
            if (!response) return;
            if (!response.ok) throw new Error(await obtenerMensajeError(response));
            const productos = await response.json();
            if (version !== versionConsultaProductos) return;
            const estadoStock = stock.value;
            renderizarProductos(esAdministrador() && ["SIN_STOCK", "LIMITE_MINIMO"].includes(estadoStock)
                ? productos.filter(producto => producto.estadoStock === estadoStock)
                : productos);
            if (desplazar) Experiencia.mostrarEnPantalla(estadoVacio, cantidadResultados, contenedorTabla);
        } catch (error) {
            if (version !== versionConsultaProductos) return;
            contenedorTabla.classList.add("oculto");
            estadoVacio.classList.add("oculto");
            mostrarMensaje(error.message || "No se pudo cargar la consulta de productos.");
        }
    }

    function construirParametros() {

        const parametros =
            new URLSearchParams();


        const id =
            idProducto.value.trim();


        const nombreLimpio =
            nombre.value.trim();


        if (id !== "") {

            parametros.set(
                "idProducto",
                id
            );
        }


        if (nombreLimpio !== "") {

            parametros.set(
                "nombre",
                nombreLimpio
            );
        }


        if (
            categoria.value !== ""
        ) {

            parametros.set(
                "idCategoria",
                categoria.value
            );
        }


        if (
            esAdministrador() && marca.value !== ""
        ) {

            parametros.set(
                "idMarca",
                marca.value
            );
        }


        if (
            estado.value !== ""
        ) {

            parametros.set(
                "estado",
                estado.value
            );
        }


        if (
            stock.value === "bajo"
        ) {

            parametros.set(
                "bajoStock",
                "true"
            );
        }


        return parametros;
    }


    // =====================================
    // RENDER
    // =====================================

    function renderizarProductos(
        productos
    ) {

        productosBody.innerHTML =
            "";


        cantidadResultados.textContent =
            `${productos.length} producto(s) encontrado(s).`;


        if (
            productos.length === 0
        ) {

            contenedorTabla.classList.add(
                "oculto"
            );


            estadoVacio.textContent =
                hayFiltrosAplicados()
                    ? "No se encontraron productos con los criterios seleccionados."
                    : "No existen productos cargados.";


            estadoVacio.classList.remove(
                "oculto"
            );


            return;
        }


        estadoVacio.classList.add(
            "oculto"
        );


        contenedorTabla.classList.remove(
            "oculto"
        );


        productos.forEach(
            producto => {

                productosBody.appendChild(
                    crearFilaProducto(
                        producto
                    )
                );
            }
        );
    }


    function crearFilaProducto(
        producto
    ) {

        const fila =
            document.createElement(
                "tr"
            );


        agregarCelda(
            fila,
            "ID",
            producto.idProducto
        );


        agregarCelda(fila, "Producto", producto.nombre);
        if (esAdministrador()) {
            const editar = document.createElement("a");
            const parametros = new URLSearchParams({ id: producto.idProducto });
            for (const campo of [idProducto, nombre, categoria, marca, estado, stock]) {
                if (campo.value) parametros.set(campo.id, campo.value);
            }
            editar.href = "/editar-producto.html?" + parametros;
            editar.textContent = "Editar";
            editar.setAttribute("aria-label", "Editar " + producto.nombre);
            fila.lastElementChild.append(" ", editar);
        }


        agregarCelda(
            fila,
            "Categoría",
            producto.categoria
                || "Sin categoría"
        );


        agregarCelda(
            fila,
            "Marca",
            producto.marca
                || "Sin marca"
        );


        const precioLista = formatearPrecio(producto.precioVenta);
        const porcentajeOferta = Number(producto.porcentajeDescuentoOferta);
        agregarCelda(fila, "Precio de lista", porcentajeOferta > 0
            ? precioLista + " · Oferta " + porcentajeOferta.toLocaleString("es-AR") + " %"
            : precioLista);


        agregarCelda(
            fila,
            "Stock libre",
            producto.stockActual
        );


        agregarCelda(
            fila,
            "Mínimo",
            producto.stockMinimo
        );


        agregarCeldaBadge(
            fila,
            "Estado",
            obtenerTextoEstado(
                producto.estado
            ),
            obtenerClaseEstado(
                producto.estado
            )
        );


        agregarCeldaBadge(
            fila,
            "Disponibilidad",
            obtenerTextoStock(
                producto.estadoStock
            ),
            obtenerClaseStock(
                producto.estadoStock
            )
        );


        return fila;
    }


    function agregarCelda(
        fila,
        etiqueta,
        valor
    ) {

        const celda =
            document.createElement(
                "td"
            );


        celda.dataset.label =
            etiqueta;


        celda.textContent =
            valor;


        fila.appendChild(
            celda
        );
    }


    function agregarCeldaBadge(
        fila,
        etiqueta,
        texto,
        clase
    ) {

        const celda =
            document.createElement(
                "td"
            );


        celda.dataset.label =
            etiqueta;


        const badge =
            document.createElement(
                "span"
            );


        badge.className =
            `badge ${clase}`;


        badge.textContent =
            texto;


        celda.appendChild(
            badge
        );


        fila.appendChild(
            celda
        );
    }


    // =====================================
    // LIMPIAR
    // =====================================

    async function limpiarFiltros() {

        formFiltros.reset();

        ocultarMensaje();


        await consultarProductos();
    }


    function hayFiltrosAplicados() {

        return (
            idProducto.value.trim() !== ""
            ||
            nombre.value.trim() !== ""
            ||
            categoria.value !== ""
            ||
            (esAdministrador() && marca.value !== "")
            ||
            estado.value !== ""
            ||
            stock.value !== ""
        );
    }


    // =====================================
    // ESTADOS
    // =====================================

    function obtenerTextoEstado(
        valor
    ) {

        if (
            valor === "ACTIVO"
        ) {

            return "Activo";
        }


        if (
            valor === "PAUSADO"
        ) {

            return "Pausado";
        }


        if (
            valor === "DISCONTINUADO"
        ) {

            return "Discontinuado";
        }


        return valor;
    }


    function obtenerClaseEstado(
        valor
    ) {

        if (
            valor === "ACTIVO"
        ) {

            return "badge-activo";
        }


        if (
            valor === "PAUSADO"
        ) {

            return "badge-pausado";
        }


        return "badge-discontinuado";
    }


    function obtenerTextoStock(
        valor
    ) {

        if (
            valor === "SIN_STOCK"
        ) {

            return "Sin stock";
        }


        if (
            valor === "BAJO_STOCK"
        ) {

            return "Bajo stock";
        }


        if (
            valor === "LIMITE_MINIMO"
        ) {

            return "Límite mínimo";
        }


        return "Disponible";
    }


    function obtenerClaseStock(
        valor
    ) {

        if (
            valor === "SIN_STOCK"
        ) {

            return "badge-sin-stock";
        }


        if (
            valor === "BAJO_STOCK"
        ) {

            return "badge-bajo-stock";
        }


        if (
            valor === "LIMITE_MINIMO"
        ) {

            return "badge-limite";
        }


        return "badge-disponible";
    }


    // =====================================
    // PRECIO
    // =====================================

    function formatearPrecio(
        valor
    ) {

        return new Intl.NumberFormat(
            "es-AR",
            {
                style:
                    "currency",

                currency:
                    "ARS"
            }
        ).format(
            Number(
                valor
            )
        );
    }


    // =====================================
    // MENSAJES
    // =====================================

    function mostrarMensaje(
        texto
    ) {

        mensaje.textContent =
            texto;


        mensaje.className =
            "mensaje mensaje-error";


        mensaje.classList.remove(
            "oculto"
        );
    }


    function ocultarMensaje() {

        mensaje.classList.add(
            "oculto"
        );
    }


    // =====================================
    // ERROR BACKEND
    // =====================================

    async function obtenerMensajeError(
        response
    ) {

        try {

            const data =
                await response.json();


            if (
                data.message
            ) {

                return data.message;
            }


            if (
                data.error
            ) {

                return data.error;
            }


        } catch (error) {

            console.error(
                "No se pudo leer el error:",
                error
            );
        }


        if (
            response.status === 400
        ) {

            return "Los filtros ingresados no son válidos.";
        }


        if (
            response.status === 403
        ) {

            return "No tenés permisos para consultar productos.";
        }


        return "No se pudo realizar la consulta.";
    }

})();
