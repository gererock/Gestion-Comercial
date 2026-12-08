(() => {
    'use strict';

    const script = document.currentScript;
    const margenDesplazamiento = 16;
    let dialogo;
    let confirmacionPendiente = false;

    function crearDialogo() {
        const ventana = document.createElement('dialog');
        ventana.className = 'ux-confirmacion';
        ventana.setAttribute('aria-labelledby', 'ux-confirmacion-titulo');
        ventana.setAttribute('aria-describedby', 'ux-confirmacion-texto');
        ventana.innerHTML = `
            <form method="dialog">
                <button class="ux-confirmacion__cerrar" value="cancelar" aria-label="Cerrar confirmación">×</button>
                <h2 id="ux-confirmacion-titulo"></h2>
                <p id="ux-confirmacion-texto"></p>
                <div class="ux-confirmacion__acciones">
                    <button value="cancelar" autofocus>Cancelar</button>
                    <button class="ux-confirmacion__aceptar" value="confirmar"></button>
                </div>
            </form>`;
        // Mantiene también la navegación Tab dentro del diálogo en los extremos.
        ventana.addEventListener('keydown', evento => {
            if (evento.key !== 'Tab') return;
            const botones = ventana.querySelectorAll('button');
            const primero = botones[0];
            const ultimo = botones[botones.length - 1];
            if (evento.shiftKey && document.activeElement === primero) {
                evento.preventDefault();
                ultimo.focus();
            } else if (!evento.shiftKey && document.activeElement === ultimo) {
                evento.preventDefault();
                primero.focus();
            }
        });
        document.body.append(ventana);
        return ventana;
    }

    function confirmar({ titulo, mensaje, aceptar, destructiva = false }) {
        dialogo ??= crearDialogo();
        if (confirmacionPendiente) return Promise.resolve(false);
        confirmacionPendiente = true;
        const origen = document.activeElement;
        dialogo.returnValue = '';
        dialogo.querySelector('h2').textContent = titulo;
        dialogo.querySelector('p').textContent = mensaje;
        dialogo.querySelector('[value="confirmar"]').textContent = aceptar;
        dialogo.classList.toggle('ux-confirmacion--destructiva', destructiva);
        return new Promise(resolver => {
            dialogo.addEventListener('close', () => {
                confirmacionPendiente = false;
                if (origen instanceof HTMLElement && origen.isConnected) origen.focus({ preventScroll: true });
                resolver(dialogo.returnValue === 'confirmar');
            }, { once: true });
            dialogo.showModal();
        });
    }

    function mostrarEnPantalla(...destinos) {
        const elemento = destinos.map(destino => typeof destino === 'string' ? document.querySelector(destino) : destino)
            .find(destino => destino?.getClientRects().length && getComputedStyle(destino).visibility === 'visible');
        if (!elemento) return;
        const rect = elemento.getBoundingClientRect();
        const cabecera = altoCabecera();
        if (rect.top >= cabecera && rect.top < innerHeight &&
            (rect.bottom <= innerHeight || rect.height > innerHeight - cabecera)) return;
        desplazarHasta(elemento, rect, cabecera);
    }

    function altoCabecera() {
        return [...document.querySelectorAll('header, [data-ux-cabecera]')]
            .map(nodo => ({ posicion: getComputedStyle(nodo).position, rect: nodo.getBoundingClientRect() }))
            .filter(item => ['fixed', 'sticky'].includes(item.posicion) && item.rect.top <= 1 && item.rect.bottom > 0)
            .reduce((alto, item) => Math.max(alto, item.rect.bottom), 0);
    }

    function mostrarInicioEnPantalla(ancla, indicador) {
        if (!ancla?.getClientRects().length || !indicador?.getClientRects().length) return;
        const inicio = ancla.getBoundingClientRect();
        const fin = indicador.getBoundingClientRect();
        const cabecera = altoCabecera();
        const alturaDisponible = innerHeight - cabecera;
        if (inicio.top >= cabecera && inicio.top < innerHeight &&
            inicio.top + Math.min(fin.bottom - inicio.top, alturaDisponible - 16) <= innerHeight) return;
        desplazarHasta(ancla, inicio, cabecera);
    }

    function desplazarHasta(elemento, rect, cabecera) {
        if (elemento.closest('dialog[open]')) return;
        window.scrollTo({
            top: window.scrollY + rect.top - cabecera - margenDesplazamiento,
            behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth'
        });
    }

    function alinearInicioEnPantalla(ancla, bloque) {
        if (!ancla?.getClientRects().length || ancla.closest('dialog[open]')) return;
        const cabecera = altoCabecera();
        const inicio = ancla.getBoundingClientRect();
        const desplazamiento = inicio.top - cabecera - margenDesplazamiento;
        if (Math.abs(desplazamiento) <= 1) return;

        const pagina = document.scrollingElement;
        const recorrido = pagina.scrollHeight - pagina.clientHeight;
        const destino = window.scrollY + desplazamiento;
        // Una lista corta o vacía también debe poder llegar debajo del encabezado.
        if (destino > recorrido && bloque?.getClientRects().length) {
            const caja = bloque.getBoundingClientRect();
            const inicioBloque = window.scrollY + caja.top;
            bloque.style.minBlockSize = `${Math.ceil(destino + pagina.clientHeight - inicioBloque)}px`;
        }
        desplazarHasta(ancla, ancla.getBoundingClientRect(), altoCabecera());
    }

    function presentarAviso(elemento, texto, tipo) {
        elemento.classList.toggle('ux-aviso--exito', tipo === 'exito');
        elemento.classList.toggle('ux-aviso--error', tipo === 'error');
        elemento.textContent = texto;
    }

    function observarMensajes(selector) {
        let ultimaEdicion = -Infinity;
        document.addEventListener('input', evento => {
            if (evento.target instanceof Element && evento.target.matches('textarea, input:not([type="checkbox"]):not([type="radio"])')) {
                ultimaEdicion = performance.now();
            }
        });
        document.addEventListener('submit', () => { ultimaEdicion = -Infinity; }, true);
        document.querySelectorAll(selector).forEach(mensaje => {
            if (!mensaje.hasAttribute('role') && !mensaje.hasAttribute('aria-live')) mensaje.setAttribute('role', 'status');
            mensaje.setAttribute('aria-atomic', 'true');
            let textoAnterior = '';
            let revision = 0;
            new MutationObserver(() => {
                const actual = ++revision;
                const texto = mensaje.textContent.trim();
                if (!texto || /^(cargando|guardando|buscando|procesando|confirmando)\b/i.test(texto) ||
                    !mensaje.getClientRects().length) {
                    textoAnterior = '';
                    return;
                }
                if (texto === textoAnterior) return;
                textoAnterior = texto;
                requestAnimationFrame(() => {
                    if (actual === revision && performance.now() - ultimaEdicion > 400 &&
                        !document.querySelector('dialog[open]')) mostrarEnPantalla(mensaje);
                });
            }).observe(mensaje, { childList: true, characterData: true, subtree: true, attributes: true, attributeFilter: ['class', 'hidden'] });
        });
    }

    function filtrosClientes(parametros) {
        const filtros = new URLSearchParams();
        const busqueda = parametros.get('busqueda')?.trim();
        const estado = parametros.get('estado');
        if (busqueda && busqueda.length <= 120 && /[\p{L}\p{N}]/u.test(busqueda)) filtros.set('busqueda', busqueda);
        if (estado === 'true' || estado === 'false' || estado === '') filtros.set('estado', estado);
        return filtros;
    }

    function regresoCliente(parametros, id = null) {
        const origen = parametros.get('origen');
        if (origen === 'listado') {
            return { ruta: conFiltrosClientes('/vendedor/clientes.html', parametros), texto: '← Volver a clientes' };
        }
        if (id !== null && (origen === 'detalle' || origen === null)) {
            return { ruta: conFiltrosClientes('/vendedor/cliente-detalle.html?id=' + id, parametros), texto: '← Volver al detalle' };
        }
        return { ruta: '/admin/index.html', texto: '← Volver al panel' };
    }

    function conFiltrosClientes(ruta, parametros) {
        const filtros = filtrosClientes(parametros);
        return filtros.size ? ruta + (ruta.includes('?') ? '&' : '?') + filtros : ruta;
    }

    window.Experiencia = {
        confirmar, mostrarEnPantalla, mostrarInicioEnPantalla, alinearInicioEnPantalla, presentarAviso,
        filtrosClientes, conFiltrosClientes, regresoCliente
    };
    if (script?.dataset.mensajes) observarMensajes(script.dataset.mensajes);
})();
