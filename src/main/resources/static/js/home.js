(() => {

    'use strict';


    /* =====================================================
       ELEMENTOS GENERALES
       ===================================================== */

    const navToggle =
        document.getElementById('nav-toggle');

    const mainNav =
        document.getElementById('main-nav');


    const accountLink =
        document.getElementById('account-link');

    const footerAccountLink =
        document.getElementById('footer-account-link');


    /* =====================================================
       IMÁGENES
       ===================================================== */

    const logoHeader =
        document.getElementById('logo-header');

    const logoFooter =
        document.getElementById('logo-footer');

    const portada =
        document.getElementById('imagen-portada');

    const imagenNosotros =
        document.getElementById('imagen-nosotros');


    /* =====================================================
       EQUIPO Y GALERÍA
       ===================================================== */



    const HISTORIA_TIEMPO_ROTACION =
        5000;


    /* =====================================================
       CARGAR DATOS
       ===================================================== */

    async function cargarDatosComercio() {

        try {

            const response =
                await fetch('/data/comercio.json');


            if (!response.ok) {

                throw new Error(
                    'No se pudieron cargar los datos del comercio.'
                );

            }


            const comercio =
                await response.json();


            aplicarDatosComercio(
                comercio
            );


        } catch (error) {

            console.error(
                'Error al cargar los datos del comercio:',
                error
            );

        }

    }


    /* =====================================================
       APLICAR DATOS
       ===================================================== */

    function aplicarDatosComercio(
        comercio
    ) {

        /* Nombre */

        establecerTexto(
            'nombre-comercio',
            comercio.nombre
        );

        establecerTexto(
            'nombre-comercio-header',
            comercio.nombre
        );

        establecerTexto(
            'nombre-comercio-footer',
            comercio.nombre
        );

        establecerTexto(
            'footer-copyright-nombre',
            comercio.nombre
        );


        /* Descripción */

        establecerTexto(
            'descripcion-comercio',
            comercio.descripcion
        );

        establecerTexto(
            'descripcion-comercio-footer',
            comercio.descripcion
        );


        /* Institucional */

        establecerTexto(
            'texto-nosotros',
            comercio.sobreNosotros
        );

        establecerTexto(
            'texto-historia',
            comercio.historia
        );


        /* Ubicación */

        establecerTexto(
            'direccion-comercio',
            comercio.direccion
        );

        establecerTexto(
            'localidad-comercio',
            comercio.localidad
        );

        establecerTexto(
            'provincia-comercio',
            comercio.provincia
        );


        establecerTexto(
            'footer-direccion',
            comercio.direccion
        );

        establecerTexto(
            'footer-localidad',
            comercio.localidad
        );

        establecerTexto(
            'footer-provincia',
            comercio.provincia
        );


        aplicarHorarios(
            comercio.horarios
        );


        aplicarMapa(
            comercio.mapaUrl
        );


        /* Contacto */

        establecerTexto(
            'telefono-comercio',
            comercio.telefono
        );

        establecerTexto(
            'correo-comercio',
            comercio.correo
        );


        aplicarTelefono(
            comercio.telefono
        );


        aplicarCorreo(
            comercio.correo
        );


        aplicarWhatsapp(
            comercio.whatsapp,
            comercio.whatsappMensaje
        );


        aplicarInstagram(
            comercio.instagram
        );


        /* Imágenes */

        aplicarImagen(
            logoHeader,
            comercio.logo
        );


        aplicarImagen(
            logoFooter,
            comercio.logo
        );


        aplicarImagen(
            portada,
            comercio.portada
        );


        aplicarImagen(
            imagenNosotros,
            comercio.imagenNosotros
        );


        /* Equipo */

        renderizarEquipo(
            comercio.equipo
        );


        /* Galería */

        renderizarGaleria(
            comercio.imagenesSecundarias
        );


        /* Catálogo */

        aplicarRutaCatalogo(
            comercio.catalogoUrl
        );


        /* Título */

        if (
            typeof comercio.nombre === 'string'
            && comercio.nombre.trim() !== ''
        ) {

            document.title =
                `${comercio.nombre.trim()} | Inicio`;

        }

    }


    /* =====================================================
       TEXTO
       ===================================================== */

    function establecerTexto(
        id,
        valor
    ) {

        const elemento =
            document.getElementById(id);


        if (!elemento) {
            return;
        }


        if (
            typeof valor !== 'string'
            ||
            valor.trim() === ''
        ) {

            elemento.textContent =
                '';

            return;
        }


        elemento.textContent =
            valor.trim();

    }


    /* =====================================================
       IMÁGENES
       ===================================================== */

    function aplicarImagen(
        elemento,
        ruta
    ) {

        if (!elemento) {
            return;
        }


        if (
            typeof ruta !== 'string'
            || ruta.trim() === ''
        ) {

            elemento.remove();

            return;
        }


        elemento.src =
            ruta.trim();

    }


    function configurarImagen(
        elemento
    ) {

        if (!elemento) {
            return;
        }


        elemento.addEventListener(
            'load',
            () => {

                elemento.classList.add(
                    'is-loaded'
                );

            }
        );


        elemento.addEventListener(
            'error',
            () => {

                elemento.classList.remove(
                    'is-loaded'
                );

            }
        );


        if (
            elemento.complete
            && elemento.naturalWidth > 0
        ) {

            elemento.classList.add(
                'is-loaded'
            );

        }

    }


    /* =====================================================
       MUESTRARIO - NUESTRA HISTORIA
       ===================================================== */

    function renderizarEquipo(imagenes) {
        renderizarFotos('equipo-lista', imagenes);
    }

    function renderizarGaleria(imagenes) {
        renderizarFotos('galeria-comercio', imagenes);
    }

    function renderizarFotos(id, imagenes) {
        const contenedor = document.getElementById(id);
        if (!contenedor || !Array.isArray(imagenes)) return;

        contenedor.replaceChildren(...imagenes.map(foto => {
            const imagen = document.createElement('img');
            imagen.src = foto.imagen;
            imagen.alt = foto.descripcion;
            imagen.width = foto.ancho;
            imagen.height = foto.alto;
            imagen.loading = 'lazy';
            imagen.decoding = 'async';
            return imagen;
        }));
    }

    function aplicarHorarios(
        horarios
    ) {

        const contenedor =
            document.getElementById(
                'horarios-comercio'
            );


        if (!contenedor) {
            return;
        }


        contenedor.innerHTML =
            '';


        if (
            !Array.isArray(horarios)
            ||
            horarios.length === 0
        ) {

            const parrafo =
                document.createElement(
                    'p'
                );


            parrafo.textContent =
                'Horarios no informados.';


            contenedor.appendChild(
                parrafo
            );


            return;
        }


        const horariosValidos =
            horarios.filter(
                horario =>
                    typeof horario === 'string'
                    &&
                    horario.trim() !== ''
            );


        if (
            horariosValidos.length === 0
        ) {

            const parrafo =
                document.createElement(
                    'p'
                );


            parrafo.textContent =
                'Horarios no informados.';


            contenedor.appendChild(
                parrafo
            );


            return;
        }


        horariosValidos.forEach(
            horario => {

                const parrafo =
                    document.createElement(
                        'p'
                    );


                parrafo.textContent =
                    horario.trim();


                contenedor.appendChild(
                    parrafo
                );
            }
        );

    }


    /* =====================================================
       MAPA
       ===================================================== */

    function aplicarMapa(
        ruta
    ) {

        const mapa =
            document.getElementById(
                'mapa-comercio'
            );


        if (!mapa) {
            return;
        }


        const contenedor =
            mapa.closest(
                '.map-wrapper'
            );


        if (
            typeof ruta !== 'string'
            ||
            ruta.trim() === ''
        ) {

            mapa.removeAttribute(
                'src'
            );


            if (contenedor) {

                contenedor.hidden =
                    true;
            }


            return;
        }


        mapa.src =
            ruta.trim();


        if (contenedor) {

            contenedor.hidden =
                false;
        }

    }


    /* =====================================================
       TELÉFONO
       ===================================================== */

    function aplicarTelefono(
        telefono
    ) {

        const enlaces = [

            document.getElementById(
                'telefono-link'
            ),

            document.getElementById(
                'footer-telefono-link'
            )

        ];


        if (
            typeof telefono !== 'string'
            ||
            telefono.trim() === ''
        ) {

            enlaces.forEach(
                enlace => {

                    if (enlace) {

                        enlace.hidden =
                            true;
                    }
                }
            );


            return;
        }


        const numero =
            telefono.replace(
                /\D/g,
                ''
            );


        enlaces.forEach(
            enlace => {

                if (!enlace) {
                    return;
                }


                enlace.hidden =
                    false;


                enlace.href =
                    `tel:+54${numero}`;


                if (
                    enlace.id ===
                    'footer-telefono-link'
                ) {

                    enlace.textContent =
                        telefono.trim();
                }

            }
        );

    }


    /* =====================================================
       CORREO
       ===================================================== */

    function aplicarCorreo(
        correo
    ) {

        const enlaces = [

            document.getElementById(
                'correo-link'
            ),

            document.getElementById(
                'footer-correo-link'
            )

        ];


        if (
            typeof correo !== 'string'
            ||
            correo.trim() === ''
        ) {

            enlaces.forEach(
                enlace => {

                    if (enlace) {

                        enlace.hidden =
                            true;
                    }
                }
            );


            return;
        }


        enlaces.forEach(
            enlace => {

                if (!enlace) {
                    return;
                }


                enlace.hidden =
                    false;


                enlace.href =
                    `mailto:${correo.trim()}`;


                if (
                    enlace.id ===
                    'footer-correo-link'
                ) {

                    enlace.textContent =
                        correo.trim();
                }

            }
        );

    }


    /* =====================================================
       WHATSAPP
       ===================================================== */

    function aplicarWhatsapp(
        numero,
        mensaje
    ) {

        const enlaces = [

            document.getElementById(
                'whatsapp-link'
            ),

            document.getElementById(
                'footer-whatsapp-link'
            )

        ];


        if (
            typeof numero !== 'string'
            ||
            numero.trim() === ''
        ) {

            enlaces.forEach(
                enlace => {

                    if (enlace) {

                        enlace.hidden =
                            true;
                    }
                }
            );


            return;
        }


        const numeroLimpio =
            numero.replace(
                /\D/g,
                ''
            );


        let ruta =
            `https://wa.me/${numeroLimpio}`;


        if (
            typeof mensaje === 'string'
            &&
            mensaje.trim() !== ''
        ) {

            ruta +=
                `?text=${encodeURIComponent(
                    mensaje.trim()
                )}`;
        }


        enlaces.forEach(
            enlace => {

                if (!enlace) {
                    return;
                }


                enlace.hidden =
                    false;


                enlace.href =
                    ruta;
            }
        );

    }


    /* =====================================================
       INSTAGRAM
       ===================================================== */

    function aplicarInstagram(
        ruta
    ) {

        const enlaces = [

            document.getElementById(
                'instagram-link'
            ),

            document.getElementById(
                'footer-instagram-link'
            )

        ];


        if (
            typeof ruta !== 'string'
            ||
            ruta.trim() === ''
        ) {

            enlaces.forEach(
                enlace => {

                    if (enlace) {

                        enlace.hidden =
                            true;
                    }
                }
            );


            return;
        }


        enlaces.forEach(
            enlace => {

                if (!enlace) {
                    return;
                }


                enlace.hidden =
                    false;


                enlace.href =
                    ruta.trim();
            }
        );

    }


    /* =====================================================
       CATÁLOGO
       ===================================================== */

    function aplicarRutaCatalogo(
        ruta
    ) {

        if (
            typeof ruta !== 'string'
            || ruta.trim() === ''
        ) {
            return;
        }


        const enlaces = [

            document.getElementById(
                'shop-link-header'
            ),

            document.getElementById(
                'shop-link-hero'
            ),

            document.getElementById(
                'shop-link-footer'
            )

        ];


        enlaces.forEach(
            enlace => {

                if (enlace) {

                    enlace.href =
                        ruta.trim();

                }

            }
        );

    }


    /* =====================================================
       SESIÓN / MI CUENTA
       ===================================================== */

    function configurarAccesoCuenta() {

        const enlaces = [
            accountLink,
            footerAccountLink
        ];


        if (
            typeof Auth === 'undefined'
        ) {
            return;
        }


        const token =
            Auth.obtenerToken();

        const rol =
            Auth.obtenerRol();


        let texto =
            'Ingresar';


        let ruta =
            '/login/index.html';


        if (
            token
            && rol
        ) {

            texto =
                'Mi cuenta';


            ruta =
                Auth.obtenerRutaPorRol(
                    rol
                );

        }


        enlaces.forEach(
            enlace => {

                if (!enlace) {
                    return;
                }


                enlace.textContent =
                    texto;


                enlace.href =
                    ruta;

            }
        );

    }


    /* =====================================================
       SECCIÓN ACTIVA
       ===================================================== */

    function configurarSeccionActiva() {

        const enlaces =
            Array.from(
                document.querySelectorAll(
                    '.main-nav__link[data-section]'
                )
            );


        if (
            enlaces.length === 0
        ) {
            return;
        }


        function actualizar() {

            const referencia =
                150;


            let enlaceActivo =
                enlaces[0];


            let menorDistancia =
                Number.POSITIVE_INFINITY;


            enlaces.forEach(
                enlace => {

                    const id =
                        enlace.dataset.section;


                    const seccion =
                        document.getElementById(
                            id
                        );


                    if (!seccion) {
                        return;
                    }


                    const rect =
                        seccion.getBoundingClientRect();


                    if (
                        rect.bottom <= 0
                        || rect.top >= window.innerHeight
                    ) {
                        return;
                    }


                    const distancia =
                        Math.abs(
                            rect.top - referencia
                        );


                    if (
                        distancia < menorDistancia
                    ) {

                        menorDistancia =
                            distancia;


                        enlaceActivo =
                            enlace;

                    }

                }
            );


            enlaces.forEach(
                enlace => {

                    const activo =
                        enlace === enlaceActivo;


                    enlace.classList.toggle(
                        'is-active',
                        activo
                    );


                    if (activo) {

                        enlace.setAttribute(
                            'aria-current',
                            'location'
                        );

                    } else {

                        enlace.removeAttribute(
                            'aria-current'
                        );

                    }

                }
            );

        }


        window.addEventListener(
            'scroll',
            actualizar,
            {
                passive: true
            }
        );


        window.addEventListener(
            'resize',
            actualizar
        );


        actualizar();

    }


    /* =====================================================
       NAVBAR MOBILE
       ===================================================== */

    function abrirMenu() {

        if (
            !mainNav
            || !navToggle
        ) {
            return;
        }


        mainNav.classList.add(
            'is-open'
        );


        navToggle.classList.add(
            'is-active'
        );


        navToggle.setAttribute(
            'aria-expanded',
            'true'
        );


        navToggle.setAttribute(
            'aria-label',
            'Cerrar menú'
        );


        document.body.classList.add(
            'nav-open'
        );

    }


    function cerrarMenu() {

        if (
            !mainNav
            || !navToggle
        ) {
            return;
        }


        mainNav.classList.remove(
            'is-open'
        );


        navToggle.classList.remove(
            'is-active'
        );


        navToggle.setAttribute(
            'aria-expanded',
            'false'
        );


        navToggle.setAttribute(
            'aria-label',
            'Abrir menú'
        );


        document.body.classList.remove(
            'nav-open'
        );

    }


    function alternarMenu() {

        if (!mainNav) {
            return;
        }


        if (
            mainNav.classList.contains(
                'is-open'
            )
        ) {

            cerrarMenu();

        } else {

            abrirMenu();

        }

    }


    function configurarNavbar() {

        if (
            !navToggle
            || !mainNav
        ) {
            return;
        }


        navToggle.addEventListener(
            'click',
            alternarMenu
        );


        mainNav
            .querySelectorAll('a')
            .forEach(
                enlace => {

                    enlace.addEventListener(
                        'click',
                        cerrarMenu
                    );

                }
            );


        document.addEventListener(
            'keydown',
            event => {

                if (
                    event.key === 'Escape'
                ) {

                    cerrarMenu();

                }

            }
        );


        window.addEventListener(
            'resize',
            () => {

                if (
                    window.innerWidth > 900
                ) {

                    cerrarMenu();

                }

            }
        );

    }


    /* =====================================================
       FOOTER
       ===================================================== */

    function cargarAnioActual() {

        const elemento =
            document.getElementById(
                'anio-actual'
            );


        if (!elemento) {
            return;
        }


        elemento.textContent =
            new Date().getFullYear();

    }


    /* =====================================================
       INICIALIZACIÓN
       ===================================================== */

    configurarNavbar();


    configurarAccesoCuenta();


    configurarSeccionActiva();




    [
        logoHeader,
        logoFooter,
        portada,
        imagenNosotros
    ].forEach(
        configurarImagen
    );


    cargarDatosComercio();


    cargarAnioActual();

})();
