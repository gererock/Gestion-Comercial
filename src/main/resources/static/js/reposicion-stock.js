(() => {

    'use strict';

    const API_PRODUCTOS = '/api/productos';
    const API_STOCK = '/api/admin/stock';
    const CANTIDAD_MAXIMA = 1000000;

    if (!Auth.requerirRol('ADMINISTRADOR')) {
        return;
    }

    const mensaje = document.getElementById('mensaje');
    const formBuscar = document.getElementById('formBuscar');
    const busqueda = document.getElementById('busqueda');
    const cargandoProductos = document.getElementById('cargandoProductos');
    const sinResultados = document.getElementById('sinResultados');
    const contenedorResultados = document.getElementById('contenedorResultados');
    const productosBody = document.getElementById('productosBody');
    const seccionReposicion = document.getElementById('seccionReposicion');
    const formReposicion = document.getElementById('formReposicion');
    const cantidad = document.getElementById('cantidad');
    const btnConfirmar = document.getElementById('btnConfirmar');
    const resultadoReposicion = document.getElementById('resultadoReposicion');

    let productoSeleccionado = null;
    const tipo = document.getElementById('tipoOperacion');
    const observacion = document.getElementById('observacion');
    const cancelar = document.getElementById('btnCancelar');
    const clavePendiente = 'gestion-stock-pendiente:' + Auth.obtenerUsuario().idUsuario;
    let pendiente = JSON.parse(sessionStorage.getItem(clavePendiente) || 'null');
    let registrando = false;

    let versionBusqueda = 0;
    iniciar();

    function iniciar() {
        mostrarUsuario();
        document.getElementById('btnCerrarSesion').addEventListener(
            'click',
            Auth.cerrarSesion
        );
        document.getElementById('btnLimpiar').addEventListener('click', limpiarBusqueda);
        document.getElementById('btnCancelar').addEventListener('click', cancelarSeleccion);
        formBuscar.addEventListener('submit', buscarProductos);
        formReposicion.addEventListener('submit', registrarReposicion);
        formReposicion.addEventListener('input', actualizarEstimacion);
        tipo.addEventListener('change', actualizarEstimacion);
        if (pendiente) {
            seleccionarProducto(pendiente.producto);
            tipo.value = pendiente.tipo;
            cantidad.value = pendiente.datos.cantidad;
            observacion.value = pendiente.datos.observacion || '';
            actualizarEstimacion();
            actualizarControles();
            mostrarError('Hay una operación sin respuesta confirmada. Reintentá con los datos originales.');
            return;
        }
        const idProductoInicial = obtenerProductoInicial();

        if (idProductoInicial) {
            busqueda.value = idProductoInicial;
            cargarProductos(idProductoInicial, { seleccionarAutomaticamente: true });
        } else {
            cargarProductos('');
        }
    }

    function mostrarUsuario() {
        const usuario = Auth.obtenerUsuario();

        if (usuario && usuario.nombre) {
            document.getElementById('nombreUsuario').textContent = usuario.nombre;
        }
    }

    function buscarProductos(event) {
        event.preventDefault();
        const error = validarBusqueda(busqueda.value);

        if (error) {
            mostrarError(error);
            return;
        }

        cargarProductos(busqueda.value.trim(), { desplazar: true });
    }

    async function cargarProductos(termino, { seleccionarAutomaticamente = false, desplazar = false, conservarMensaje = false } = {}) {
        const version = ++versionBusqueda;
        if (!conservarMensaje) ocultarMensaje();
        cargandoProductos.classList.remove('oculto');
        sinResultados.classList.add('oculto');
        contenedorResultados.classList.add('oculto');

        try {
            const parametros = new URLSearchParams();

            if (termino) {
                parametros.set(/^\d+$/.test(termino) ? 'idProducto' : 'nombre', termino);
            }

            const url = parametros.size > 0
                    ? `${API_PRODUCTOS}?${parametros}`
                    : API_PRODUCTOS;
            const response = await Auth.fetchAutenticado(url);

            if (!response) return;
            if (!response.ok) throw new Error(await obtenerMensajeError(response));

            const productos = await response.json();
            if (version !== versionBusqueda) return;
            renderizarProductos(productos, Boolean(termino));
            if (desplazar) Experiencia.mostrarEnPantalla(sinResultados, contenedorResultados);

            if (seleccionarAutomaticamente) {
                const producto = productos.find(
                        item => String(item.idProducto) === String(termino)
                );

                if (producto) {
                    seleccionarProducto(producto);
                } else {
                    mostrarError('El producto seleccionado ya no se encuentra disponible.');
                }
            }
        } catch (error) {
            if (version === versionBusqueda && !conservarMensaje) {
                mostrarError(error.message || 'No se pudieron consultar los productos.');
            }
        } finally {
            if (version === versionBusqueda) cargandoProductos.classList.add('oculto');
        }
    }

    function validarBusqueda(valor) {
        if (valor === '') return null;
        if (valor.trim() === '') return 'La búsqueda no puede contener solamente espacios.';
        if (!/[\p{L}\p{N}]/u.test(valor)) return 'Ingresá un ID o nombre de producto válido.';
        return null;
    }

    function renderizarProductos(productos, teniaFiltro) {
        productosBody.innerHTML = '';

        if (productos.length === 0) {
            sinResultados.textContent = teniaFiltro
                    ? 'No se encontró ningún producto con esa búsqueda.'
                    : 'No existen productos cargados.';
            sinResultados.classList.remove('oculto');
            return;
        }

        productos.forEach(producto => productosBody.appendChild(crearFila(producto)));
        contenedorResultados.classList.remove('oculto');
    }

    function crearFila(producto) {
        const fila = document.createElement('tr');
        agregarCelda(fila, 'ID', producto.idProducto);
        agregarCelda(fila, 'Producto', producto.nombre);

        const celdaEstado = document.createElement('td');
        celdaEstado.dataset.label = 'Estado';
        const estado = document.createElement('span');
        estado.className = `badge ${claseEstado(producto.estado)}`;
        estado.textContent = textoEstado(producto.estado);
        celdaEstado.appendChild(estado);
        fila.appendChild(celdaEstado);

        agregarCelda(fila, 'Stock actual', producto.stockActual);

        const celdaAccion = document.createElement('td');
        celdaAccion.dataset.label = 'Acción';
        const boton = document.createElement('button');
        boton.type = 'button';
        boton.className = 'btn btn-primary';
        boton.textContent = 'Seleccionar';
        boton.addEventListener('click', () => seleccionarProducto(producto));
        celdaAccion.appendChild(boton);
        fila.appendChild(celdaAccion);

        return fila;
    }

    function agregarCelda(fila, etiqueta, valor) {
        const celda = document.createElement('td');
        celda.dataset.label = etiqueta;
        celda.textContent = valor;
        fila.appendChild(celda);
    }

    function seleccionarProducto(producto) {
        if (registrando || (pendiente && producto !== pendiente.producto)) return;
        productoSeleccionado = producto;
        formReposicion.reset();
        resultadoReposicion.classList.add('oculto');
        ocultarMensaje();

        document.getElementById('productoSeleccionado').textContent = producto.nombre;
        document.getElementById('productoId').textContent = `ID ${producto.idProducto}`;
        document.getElementById('stockActual').textContent = producto.stockActual;
        document.getElementById('stockMinimo').textContent = producto.stockMinimo;
        actualizarEstimacion();

        const estado = document.getElementById('productoEstado');
        estado.textContent = textoEstado(producto.estado);
        estado.className = `badge ${claseEstado(producto.estado)}`;

        seccionReposicion.classList.remove('oculto');
        seccionReposicion.scrollIntoView({ behavior: 'smooth', block: 'start' });
        cantidad.focus({ preventScroll: true });
    }

    function actualizarEstimacion() {
        const esAjuste = tipo.value !== 'REPOSICION';
        document.getElementById('etiquetaObservacion').textContent = esAjuste
            ? 'Motivo del ajuste (obligatorio)' : 'Observación (opcional)';
        observacion.required = esAjuste;
        const valido = productoSeleccionado && !validarCantidad(cantidad.value);
        const signo = tipo.value === 'NEGATIVO' ? -1 : 1;
        document.getElementById('stockEstimado').textContent = valido
            ? Number(productoSeleccionado.stockActual) + signo * Number(cantidad.value) : '—';
    }

    function actualizarControles() {
        const bloquearDatos = registrando || pendiente !== null;
        for (const control of [tipo, cantidad, observacion, cancelar]) control.disabled = bloquearDatos;
        btnConfirmar.disabled = registrando;
        btnConfirmar.textContent = registrando ? 'Registrando…'
            : pendiente ? 'Reintentar operación' : 'Confirmar operación';
    }

    function limpiarPendiente() {
        sessionStorage.removeItem(clavePendiente);
        pendiente = null;
    }

    async function registrarReposicion(event) {
        event.preventDefault();
        if (registrando || !productoSeleccionado) return;

        ocultarMensaje();
        resultadoReposicion.classList.add('oculto');

        if (!pendiente) {
            const error = validarCantidad(cantidad.value);
            if (error) return mostrarError(error);
            const esAjuste = tipo.value !== 'REPOSICION';
            const texto = observacion.value.trim();
            if (esAjuste && !texto) return mostrarError('Ingresá el motivo del ajuste.');
            const datos = {
                idProducto: String(productoSeleccionado.idProducto),
                cantidad: cantidad.value,
                claveOperacion: crearClaveOperacion(),
                observacion: texto || null
            };
            if (esAjuste) datos.tipoAjuste = tipo.value;
            pendiente = { producto: productoSeleccionado, tipo: tipo.value, datos };
            sessionStorage.setItem(clavePendiente, JSON.stringify(pendiente));
        }

        registrando = true;
        actualizarControles();
        try {
            const ruta = pendiente.tipo === 'REPOSICION' ? '/reposiciones' : '/ajustes';
            const response = await Auth.fetchAutenticado(API_STOCK + ruta, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(pendiente.datos)
            });
            if (!response) return;
            if ([400, 404, 409, 422].includes(response.status)) {
                limpiarPendiente();
                mostrarError(await obtenerMensajeError(response));
                if (response.status === 409) await actualizarStockLibre();
                return;
            }
            if (!response.ok) throw new Error();

            const resultado = await response.json();
            limpiarPendiente();
            productoSeleccionado.stockActual = resultado.stockPosterior;
            document.getElementById('stockActual').textContent = resultado.stockPosterior;
            mostrarResultado(resultado);
            mostrarExito(resultado.mensaje);
            cantidad.value = '';
            observacion.value = '';
            actualizarEstimacion();
            await actualizarStockLibre();
            cargarProductos(busqueda.value.trim(), { conservarMensaje: true });
        } catch {
            mostrarError('No se pudo confirmar el resultado. Reintentá con los datos originales.');
        } finally {
            registrando = false;
            actualizarControles();
        }
    }

    async function actualizarStockLibre() {
        try {
            const response = await Auth.fetchAutenticado(API_PRODUCTOS + "/" + productoSeleccionado.idProducto);
            if (!response?.ok) return;
            const producto = await response.json();
            productoSeleccionado.stockActual = producto.stockActual;
            document.getElementById("stockActual").textContent = producto.stockActual;
            actualizarEstimacion();
        } catch {
            // El rechazo de la operación ya fue informado.
        }
    }

    function validarCantidad(valor) {
        if (valor === '') return 'La cantidad a reponer es obligatoria.';
        if (valor.trim() === '') return 'La cantidad no puede contener solamente espacios.';
        if (!/^[1-9][0-9]*$/.test(valor)) {
            return 'La cantidad debe ser un número entero mayor a cero.';
        }

        const numero = Number(valor);

        if (!Number.isSafeInteger(numero) || numero > CANTIDAD_MAXIMA) {
            return 'La cantidad máxima permitida por reposición es 1.000.000.';
        }

        return null;
    }

    function mostrarResultado(resultado) {
        document.getElementById('resultadoProducto').textContent = resultado.producto;
        document.getElementById('resultadoCantidad').textContent = resultado.cantidad;
        document.getElementById('resultadoAnterior').textContent = resultado.stockAnterior;
        document.getElementById('resultadoPosterior').textContent = resultado.stockPosterior;
        document.getElementById('resultadoTipo').textContent = resultado.tipoMovimiento;
        document.getElementById('resultadoOrigen').textContent = resultado.origen;
        resultadoReposicion.classList.remove('oculto');
    }

    function cancelarSeleccion() {
        if (registrando || pendiente) return;
        productoSeleccionado = null;
        cantidad.value = '';
        seccionReposicion.classList.add('oculto');
        resultadoReposicion.classList.add('oculto');
        ocultarMensaje();
    }

    function limpiarBusqueda() {
        if (registrando || pendiente) return;
        busqueda.value = '';
        cancelarSeleccion();
        cargarProductos('');
    }

    function crearClaveOperacion() {
        if (window.crypto && typeof window.crypto.randomUUID === 'function') {
            return window.crypto.randomUUID();
        }

        return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, caracter => {
            const aleatorio = Math.floor(Math.random() * 16);
            const valor = caracter === 'x' ? aleatorio : (aleatorio & 0x3) | 0x8;
            return valor.toString(16);
        });
    }

    function obtenerProductoInicial() {
        const valor = new URLSearchParams(window.location.search).get('idProducto');

        if (!valor || !/^[1-9][0-9]*$/.test(valor)) {
            return null;
        }

        const numero = Number(valor);
        return Number.isSafeInteger(numero) && numero <= 2147483647
                ? valor
                : null;
    }

    function textoEstado(estado) {
        const textos = {
            ACTIVO: 'Activo',
            PAUSADO: 'Pausado',
            DISCONTINUADO: 'Discontinuado'
        };
        return textos[estado] || estado || 'Sin estado';
    }

    function claseEstado(estado) {
        const clases = {
            ACTIVO: 'badge-activo',
            PAUSADO: 'badge-pausado',
            DISCONTINUADO: 'badge-discontinuado'
        };
        return clases[estado] || '';
    }

    async function obtenerMensajeError(response) {
        try {
            const body = await response.json();

            if (body.errors && Object.keys(body.errors).length > 0) {
                return Object.values(body.errors).join(' ');
            }

            return body.message || body.mensaje || 'No se pudo completar la operación.';
        } catch {
            return 'No se pudo completar la operación.';
        }
    }

    function mostrarError(texto) {
        mensaje.textContent = texto;
        mensaje.className = 'mensaje mensaje-error';
    }

    function mostrarExito(texto) {
        mensaje.textContent = texto;
        mensaje.className = 'mensaje mensaje-exito';
    }

    function ocultarMensaje() {
        mensaje.textContent = '';
        mensaje.className = 'mensaje oculto';
    }

})();
