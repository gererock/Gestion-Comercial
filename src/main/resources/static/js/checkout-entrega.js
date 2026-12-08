(() => {
    'use strict';

    if (!Auth.requerirRol('CLIENTE')) return;

    const PAGO = 'checkout_medio_pago_id';
    const ENTREGA = 'checkout_medio_entrega';
    const DIRECCION = 'checkout_direccion_envio_id';
    const $ = id => document.getElementById(id);
    const form = $('delivery-form');
    const envio = form.querySelector('[value="ENVIO"]');
    const continuar = $('delivery-continue');
    const reintentar = $('reintentar-envio');
    const estado = $('shipping-status');
    const aviso = $('checkout-message');
    const idPago = Number(sessionStorage.getItem(PAGO));
    let verificando = false;

    iniciar();

    function iniciar() {
        $('checkout-user-name').textContent = Auth.obtenerUsuario()?.nombre || 'Cliente';
        $('checkout-logout').addEventListener('click', Auth.cerrarSesion);
        if (!Carrito.obtenerCarrito().length) {
            window.location.replace('/carrito/index.html');
            return;
        }
        if (!Number.isSafeInteger(idPago) || idPago <= 0) {
            window.location.replace('/cliente/checkout-medio-pago.html');
            return;
        }

        $('checkout-product-count').textContent = Carrito.obtenerCantidadTotal();
        const guardado = sessionStorage.getItem(ENTREGA);
        for (const radio of form.elements.medioEntrega) {
            radio.checked = radio.value === guardado;
            radio.addEventListener('change', () => seleccionar(radio.value));
        }
        actualizarSeleccion();
        reintentar.addEventListener('click', verificarEnvio);
        form.addEventListener('submit', avanzar);
        mostrarMedioPago();
        verificarEnvio();
    }

    async function mostrarMedioPago() {
        const resumen = $('checkout-payment-summary');
        try {
            const respuesta = await Auth.fetchAutenticado(`/api/cliente/medios-pago/${idPago}`);
            if (!respuesta?.ok) throw new Error();
            const medio = await respuesta.json();
            resumen.textContent = medio.activo ? medio.nombre : 'Ya no está disponible';
        } catch {
            resumen.textContent = 'No pudimos consultar el medio de pago';
        }
    }

    function seleccionar(valor) {
        sessionStorage.setItem(ENTREGA, valor);
        if (valor !== 'ENVIO') sessionStorage.removeItem(DIRECCION);
        aviso.classList.add('hidden');
        actualizarSeleccion();
    }

    function actualizarSeleccion() {
        for (const radio of form.elements.medioEntrega) {
            radio.closest('.delivery-option').classList.toggle('is-selected', radio.checked);
        }
        const valor = form.elements.medioEntrega.value;
        $('checkout-delivery-summary').textContent = {
            RETIRO_LOCAL: 'Retiro en el local',
            ENVIO: 'Envío a domicilio'
        }[valor] || 'Sin seleccionar';
    }

    async function verificarEnvio() {
        if (verificando) return false;
        verificando = true;
        reintentar.hidden = true;
        envio.disabled = true;
        estado.textContent = 'Consultando las condiciones de envío…';
        try {
            const [respuesta, compra] = await Promise.all([
                fetch('/api/public/configuracion-comercio/envio', { cache: 'no-store' }),
                ResumenCompra.cotizar(Carrito.obtenerCarrito())
            ]);
            if (!respuesta.ok) throw new Error('No pudimos consultar las condiciones de envío.');
            const config = await respuesta.json();
            const minimo = ResumenCompra.centavos(config.montoMinimoEnvio);
            if (config.montoMinimoEnvio == null || !Number.isSafeInteger(minimo) || minimo < 0 ||
                typeof config.permiteEnvioVillaMaria !== 'boolean' ||
                typeof config.permiteEnvioVillaNueva !== 'boolean') {
                throw new Error('No pudimos consultar las condiciones de envío.');
            }
            $('checkout-total').textContent = ResumenCompra.moneda(compra.total);
            const localidades = [
                config.permiteEnvioVillaMaria && 'Villa María',
                config.permiteEnvioVillaNueva && 'Villa Nueva'
            ].filter(Boolean);
            if (!localidades.length) {
                estado.textContent = 'El comercio no tiene localidades habilitadas para envío en este momento.';
            } else if (compra.total < minimo) {
                estado.textContent = `Te faltan ${ResumenCompra.moneda(minimo - compra.total)} para acceder al envío. Mínimo: ${ResumenCompra.moneda(minimo)}.`;
            } else {
                estado.textContent = `Disponible para ${localidades.join(' y ')}. Mínimo: ${ResumenCompra.moneda(minimo)}.`;
                envio.disabled = false;
            }
        } catch (error) {
            estado.textContent = error instanceof TypeError
                ? 'No pudimos consultar las condiciones de envío. Podés reintentar o elegir retiro.'
                : error.message;
            reintentar.hidden = false;
        } finally {
            verificando = false;
            envio.closest('.delivery-option').classList.toggle('is-disabled', envio.disabled);
            if (envio.disabled && envio.checked) {
                envio.checked = false;
                sessionStorage.removeItem(ENTREGA);
                sessionStorage.removeItem(DIRECCION);
                actualizarSeleccion();
            }
        }
        return !envio.disabled;
    }

    async function avanzar(event) {
        event.preventDefault();
        if (continuar.disabled) return;
        const valor = form.elements.medioEntrega.value;
        aviso.classList.add('hidden');
        if (valor === 'RETIRO_LOCAL') {
            seleccionar(valor);
            window.location.href = '/cliente/checkout-confirmar.html';
        } else if (valor === 'ENVIO' && !verificando) {
            continuar.disabled = true;
            try {
                if (await verificarEnvio() && envio.checked) {
                    seleccionar(valor);
                    window.location.href = '/cliente/checkout-direccion.html';
                }
            } finally {
                continuar.disabled = false;
            }
        } else if (!valor) {
            Experiencia.presentarAviso(aviso, 'Seleccioná una modalidad de entrega para continuar.', 'error');
            aviso.classList.remove('hidden');
        }
    }
})();
