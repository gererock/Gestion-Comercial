(() => {
    "use strict";
    if (!Auth.requerirRol("ADMINISTRADOR")) return;

    const campo = id => document.getElementById(id);
    const formulario = campo("formReporte");
    const periodo = campo("periodo");
    const desde = campo("desde");
    const hasta = campo("hasta");
    const mensaje = campo("mensajeReporte");
    const resultado = campo("resultadoReporte");
    const moneda = new Intl.NumberFormat("es-AR", { style: "currency", currency: "ARS" });
    let consultaActual;

    campo("btnCerrarSesion").addEventListener("click", Auth.cerrarSesion);
    formulario.addEventListener("submit", evento => {
        evento.preventDefault();
        consultar(true);
    });
    periodo.addEventListener("change", () => {
        const rango = periodo.value === "RANGO";
        campo("rango").hidden = !rango;
        for (const fecha of [desde, hasta]) {
            fecha.required = rango;
            fecha.disabled = !rango;
        }
    });

    async function consultar(desplazar = false) {
        consultaActual?.abort();
        const consulta = new AbortController();
        consultaActual = consulta;
        const parametros = new URLSearchParams(new FormData(formulario));
        resultado.hidden = true;
        if (periodo.value === "RANGO" && desde.value > hasta.value) {
            mensaje.textContent = "La fecha desde no puede ser posterior a la fecha hasta.";
            return;
        }

        mensaje.textContent = "Cargando reporte…";
        try {
            const respuesta = await Auth.fetchAutenticado("/api/admin/reporte-general?" + parametros, {
                signal: consulta.signal
            });
            if (!respuesta || consulta.signal.aborted) return;
            const cuerpo = await respuesta.json();
            if (!respuesta.ok) throw new Error(cuerpo.message || cuerpo.mensaje || "No se pudo consultar el reporte.");
            if (consulta.signal.aborted) return;

            campo("periodoConsultado").textContent = fechaVisible(cuerpo.fechaDesde) + " al " + fechaVisible(cuerpo.fechaHasta);
            for (const [nombre, valor] of Object.entries({...cuerpo.ventas, ...cuerpo.situacion})) {
                campo(nombre).textContent = nombre.startsWith("monto") ? moneda.format(valor) : String(valor);
            }
            mensaje.textContent = "";
            resultado.hidden = false;
            if (desplazar) Experiencia.alinearInicioEnPantalla(campo("tituloVentasPeriodo"), resultado);
        } catch (error) {
            if (!consulta.signal.aborted) mensaje.textContent = error.message || "No se pudo consultar el reporte.";
        }
    }

    function fechaVisible(fecha) {
        return fecha.split("-").reverse().join("/");
    }

    consultar();
})();
