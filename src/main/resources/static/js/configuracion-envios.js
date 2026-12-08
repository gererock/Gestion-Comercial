(() => {
    if (!Auth.requerirRol('ADMINISTRADOR')) return;

    const base = '/api/configuracion-comercio/';
    const monto = document.querySelector('#montoMinimo');
    const maria = document.querySelector('#villaMaria');
    const nueva = document.querySelector('#villaNueva');

    conectar('monto', 'monto-minimo-envio',
        () => ({ montoMinimoEnvio: monto.valueAsNumber }),
        datos => { monto.value = datos.montoMinimoEnvio; });

    conectar('localidades', 'localidades-envio',
        () => ({ permiteEnvioVillaMaria: maria.checked, permiteEnvioVillaNueva: nueva.checked }),
        datos => {
            maria.checked = datos.permiteEnvioVillaMaria;
            nueva.checked = datos.permiteEnvioVillaNueva;
        });

    async function solicitar(ruta, payload) {
        const respuesta = await Auth.fetchAutenticado(base + ruta, payload);
        if (!respuesta) throw new Error('Iniciá sesión nuevamente.');
        if (respuesta.status === 403) {
            Auth.redirigirSegunRol(Auth.obtenerRol());
            throw new Error('No tenés permisos para gestionar envíos.');
        }
        const datos = await respuesta.json().catch(() => ({}));
        if (!respuesta.ok) {
            throw new Error(Object.values(datos.errors || {})[0] || datos.message || 'No se pudo completar la solicitud.');
        }
        return datos;
    }

    async function conectar(id, ruta, leer, mostrar) {
        const formulario = document.getElementById(id);
        const campos = formulario.querySelector('fieldset');
        const estado = formulario.querySelector('[role="status"]');
        const avisar = (texto, tipo) => Experiencia.presentarAviso(estado, texto, tipo);
        formulario.addEventListener('invalid', () => avisar(''), true);

        formulario.addEventListener('submit', async evento => {
            evento.preventDefault();
            if (campos.disabled) return;
            const body = JSON.stringify(leer());
            campos.disabled = true;
            avisar('Guardando…');
            try {
                mostrar(await solicitar(ruta, {
                    method: 'PUT',
                    headers: { 'Content-Type': 'application/json' },
                    body
                }));
                avisar('Cambios guardados.', 'exito');
            } catch (error) {
                avisar(error.message, 'error');
            } finally {
                campos.disabled = false;
            }
        });

        avisar('Cargando…');
        try {
            mostrar(await solicitar(ruta));
            campos.disabled = false;
            avisar('');
        } catch (error) {
            avisar(error.message + ' Recargá la página para reintentar.', 'error');
        }
    }
})();
