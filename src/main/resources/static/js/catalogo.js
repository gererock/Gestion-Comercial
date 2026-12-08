(() => {

    'use strict';
    let versionCatalogo = 0;


    const API_CATALOGO =
        '/api/public/catalogo';


    const API_FILTROS =
        '/api/public/catalogo/filtros';


    const DATA_COMERCIO =
        '/data/comercio.json';


    const grid =
        document.getElementById(
            'catalog-grid'
        );


    const resultCount =
        document.getElementById(
            'catalog-result-count'
        );


    const emptyState =
        document.getElementById(
            'catalog-empty'
        );


    const noResultsState =
        document.getElementById(
            'catalog-no-results'
        );


    const errorState =
        document.getElementById(
            'catalog-error'
        );


    const retryButton =
        document.getElementById(
            'catalog-retry'
        );


    const filterForm =
        document.getElementById(
            'catalog-filter-form'
        );


    const searchInput =
        document.getElementById(
            'catalog-search'
        );


    const categorySelect =
        document.getElementById(
            'catalog-category'
        );


    const categoryWrapper =
        document.getElementById(
            'catalog-category-wrapper'
        );


    const clearFiltersButton =
        document.getElementById(
            'catalog-clear-filters'
        );


    const clearResultsButton =
        document.getElementById(
            'catalog-clear-results'
        );


    const filterError =
        document.getElementById(
            'catalog-filter-error'
        );


    const catalogLogo =
        document.getElementById(
            'catalog-logo'
        );


    const brandName =
        document.getElementById(
            'catalog-brand-name'
        );


    const footerName =
        document.getElementById(
            'catalog-footer-name'
        );


    const accountLink =
        document.getElementById(
            'catalog-account-link'
        );


    const footerAccount =
        document.getElementById(
            'catalog-footer-account'
        );


    iniciar();


    async function iniciar() {

        configurarCuenta();

        configurarLogo();

        configurarEventos();


        cargarDatosComercio();


        await cargarFiltros();

        await cargarCatalogo();

    }


    // =========================================
    // EVENTOS
    // =========================================

    function configurarEventos() {

        if (
            retryButton
        ) {

            retryButton.addEventListener(
                'click',
                cargarCatalogo
            );
        }


        if (
            filterForm
        ) {

            filterForm.addEventListener(
                'submit',
                event => {

                    event.preventDefault();

                    ejecutarBusqueda(true);
                }
            );
        }


        if (
            categorySelect
        ) {

            categorySelect.addEventListener(
                'change',
                () => ejecutarBusqueda(true)
            );
        }

        if (
            clearFiltersButton
        ) {

            clearFiltersButton.addEventListener(
                'click',
                limpiarFiltros
            );
        }


        if (
            clearResultsButton
        ) {

            clearResultsButton.addEventListener(
                'click',
                limpiarFiltros
            );
        }


        if (
            searchInput
        ) {

            searchInput.addEventListener(
                'input',
                () => {

                    ocultarErrorFiltro();


                    if (
                        searchInput.value.trim() === ''
                    ) {

                        searchInput.value =
                            '';
                    }
                }
            );
        }

    }


    // =========================================
    // FILTROS
    // =========================================

    async function cargarFiltros() {

        try {

            const response =
                await fetch(
                    API_FILTROS,
                    {
                        headers: {
                            'Accept':
                                'application/json'
                        }
                    }
                );


            if (
                !response.ok
            ) {

                throw new Error(
                    'No se pudieron cargar los filtros.'
                );
            }


            const filtros =
                await response.json();


            cargarOpcionesSelect(
                categorySelect,
                filtros.categorias,
                'Todas las categorías'
            );

            actualizarVisibilidadFiltro(
                categoryWrapper,
                filtros.categorias
            );

        } catch (error) {

            console.error(
                'Error al cargar filtros:',
                error
            );


            if (
                categoryWrapper
            ) {

                categoryWrapper.hidden =
                    true;
            }

        }

    }


    function cargarOpcionesSelect(
        select,
        opciones,
        textoInicial
    ) {

        if (
            !select
        ) {

            return;
        }


        select.innerHTML =
            '';


        const optionInicial =
            document.createElement(
                'option'
            );


        optionInicial.value =
            '';


        optionInicial.textContent =
            textoInicial;


        select.appendChild(
            optionInicial
        );


        if (
            !Array.isArray(
                opciones
            )
        ) {

            return;
        }


        opciones.forEach(
            opcion => {

                const option =
                    document.createElement(
                        'option'
                    );


                option.value =
                    opcion.id;


                option.textContent =
                    opcion.nombre;


                select.appendChild(
                    option
                );
            }
        );

    }


    function actualizarVisibilidadFiltro(
        wrapper,
        opciones
    ) {

        if (
            !wrapper
        ) {

            return;
        }


        wrapper.hidden =
            !Array.isArray(
                opciones
            )
            ||
            opciones.length === 0;

    }


    // =========================================
    // BÚSQUEDA
    // =========================================

    async function ejecutarBusqueda(desplazar = false) {

        ocultarErrorFiltro();


        const nombre =
            searchInput
                ? searchInput.value.trim()
                : '';


        if (
            !validarBusqueda(
                nombre
            )
        ) {

            return;
        }


        if (
            searchInput
        ) {

            searchInput.value =
                nombre;
        }


        await cargarCatalogo(desplazar === true);

    }


    function validarBusqueda(
        nombre
    ) {

        if (
            nombre.length > 120
        ) {

            mostrarErrorFiltro(
                'La búsqueda no puede superar los 120 caracteres.'
            );


            return false;
        }


        if (
            nombre !== ''
            &&
            !/[\p{L}\p{N}]/u.test(
                nombre
            )
        ) {

            mostrarErrorFiltro(
                'La búsqueda debe contener al menos una letra o un número.'
            );


            return false;
        }


        return true;

    }


    // =========================================
    // CATÁLOGO
    // =========================================

    async function cargarCatalogo(desplazar = false) {
        const version = ++versionCatalogo;

        ocultarEstados();

        ocultarErrorFiltro();


        if (
            resultCount
        ) {

            resultCount.textContent =
                'Cargando productos...';
        }


        try {

            const response =
                await fetch(
                    construirUrlCatalogo(),
                    {
                        headers: {
                            'Accept':
                                'application/json'
                        }
                    }
                );


            if (
                !response.ok
            ) {

                throw new Error(
                    'No se pudo cargar el catálogo.'
                );
            }


            const items =
                await response.json();
            if (version !== versionCatalogo) return;


            if (
                !Array.isArray(
                    items
                )
            ) {

                throw new Error(
                    'La respuesta del catálogo no es válida.'
                );
            }


            renderizarCatalogo(
                items
            );
            if (desplazar === true) {
                Experiencia.alinearInicioEnPantalla(
                    document.getElementById('catalog-results-title'),
                    document.querySelector('.catalog-products')
                );
            }


        } catch (error) {

            if (version !== versionCatalogo) return;
            console.error(
                'Error al cargar catálogo:',
                error
            );


            mostrarError();

        }

    }


    function construirUrlCatalogo() {

        const parametros =
            new URLSearchParams();


        const nombre =
            searchInput
                ? searchInput.value.trim()
                : '';


        const idCategoria =
            categorySelect
                ? categorySelect.value
                : '';

        if (
            nombre !== ''
        ) {

            parametros.set(
                'nombre',
                nombre
            );
        }


        if (
            idCategoria !== ''
        ) {

            parametros.set(
                'idCategoria',
                idCategoria
            );
        }

        const query =
            parametros.toString();


        return query
            ? `${API_CATALOGO}?${query}`
            : API_CATALOGO;

    }


    // =========================================
    // LIMPIAR FILTROS
    // =========================================

    async function limpiarFiltros() {

        if (
            searchInput
        ) {

            searchInput.value =
                '';
        }


        if (
            categorySelect
        ) {

            categorySelect.value =
                '';
        }

        ocultarErrorFiltro();


        await cargarCatalogo(true);

    }


    // =========================================
    // RENDER CATÁLOGO
    // =========================================

    function renderizarCatalogo(
        items
    ) {

        grid.innerHTML =
            '';


        if (
            items.length === 0
        ) {

            resultCount.textContent =
                '0 productos encontrados';


            if (
                hayFiltrosActivos()
            ) {

                noResultsState.classList.remove(
                    'hidden'
                );


            } else {

                emptyState.classList.remove(
                    'hidden'
                );
            }


            return;
        }


        resultCount.textContent =
            crearTextoCantidad(
                items.length
            );


        items.forEach(
            item => {

                grid.appendChild(
                    crearCard(
                        item
                    )
                );
            }
        );

    }


    function hayFiltrosActivos() {

        const nombre =
            searchInput
                ? searchInput.value.trim()
                : '';


        const categoria =
            categorySelect
                ? categorySelect.value
                : '';

        return nombre !== '' || categoria !== '';

    }


    function crearTextoCantidad(
        cantidad
    ) {

        return cantidad === 1
            ? '1 producto encontrado'
            : `${cantidad} productos encontrados`;

    }


    // =========================================
    // CARD - US02 / US04 / US05
    // =========================================

    function crearCard(
        item
    ) {

        const card = document.createElement('a');
        card.className = 'product-card product-card--link';
        card.href = '/catalogo/producto.html?id=' + encodeURIComponent(item.idProducto);
        card.setAttribute('aria-label', 'Ver detalle de ' + (item.nombre || 'producto'));

        const imageContainer =
            document.createElement(
                'div'
            );


        imageContainer.className =
            'product-card__image';


        imageContainer.appendChild(
            crearFallbackImagen()
        );


        const badges =
            document.createElement(
                'div'
            );


        badges.className =
            'product-card__badges';


        if (
            !item.disponible
        ) {

            badges.appendChild(
                crearBadge(
                    'Sin stock',
                    'product-card__badge--out'
                )
            );
        }

        imageContainer.appendChild(
            badges
        );


        if (
            typeof item.imagenUrl === 'string'
            &&
            item.imagenUrl.trim() !== ''
        ) {

            imageContainer.appendChild(
                crearImagenProducto(
                    item.imagenUrl,
                    item.nombre
                )
            );
        }


        const info =
            document.createElement(
                'div'
            );


        info.className =
            'product-card__info';


        const type =
            document.createElement(
                'p'
            );


        type.className =
            'product-card__type';


        type.textContent = 'Producto';


        const productName =
            document.createElement(
                'h2'
            );


        productName.className =
            'product-card__name';


        productName.textContent =
            item.nombre
            ||
            'Producto';


        const productPrice =
            document.createElement(
                'p'
            );


        productPrice.className =
            'product-card__price';


        if (item.precioOriginal != null && Number(item.porcentajeDescuentoOferta) > 0) {
            const anterior = document.createElement('del');
            anterior.className = 'product-card__original-price';
            anterior.textContent = formatearPrecio(item.precioOriginal);
            anterior.setAttribute('aria-label', 'Precio original: ' + anterior.textContent);
            const oferta = document.createElement('span');
            oferta.className = 'product-card__discount';
            oferta.textContent = `−${new Intl.NumberFormat('es-AR').format(item.porcentajeDescuentoOferta)} %`;
            productPrice.append(anterior, oferta);
        }
        const precio = document.createElement('span');
        precio.className = 'product-card__final-price';
        precio.textContent = formatearPrecio(item.precio);
        productPrice.append(precio);


        const availability =
            document.createElement(
                'p'
            );


        availability.className =
            'product-card__availability';


        if (
            item.disponible
        ) {

            availability.textContent =
                'Disponible';


        } else {

            availability.textContent =
                'Sin stock';


            availability.classList.add(
                'product-card__availability--out'
            );
        }


        info.appendChild(
            type
        );


        info.appendChild(
            productName
        );


        info.appendChild(
            productPrice
        );


        info.appendChild(
            availability
        );


        card.appendChild(
            imageContainer
        );


        card.appendChild(
            info
        );


        return card;

    }


    // =========================================
    // IMAGEN
    // =========================================

    function crearFallbackImagen() {

        const fallback =
            document.createElement(
                'div'
            );


        fallback.className =
            'product-card__fallback';


        const mark =
            document.createElement(
                'span'
            );


        mark.className =
            'product-card__fallback-mark';


        mark.textContent =
            'TD';


        const text =
            document.createElement(
                'span'
            );


        text.className =
            'product-card__fallback-text';


        text.textContent =
            'Sin imagen';


        fallback.appendChild(
            mark
        );


        fallback.appendChild(
            text
        );


        return fallback;

    }


    function crearImagenProducto(
        ruta,
        nombre
    ) {

        const img =
            document.createElement(
                'img'
            );


        img.className =
            'product-card__img';


        img.alt =
            nombre
                ? `Imagen de ${nombre}`
                : 'Imagen del producto';


        img.loading =
            'lazy';


        img.addEventListener(
            'load',
            () => {

                img.classList.add(
                    'is-loaded'
                );
            }
        );


        img.addEventListener(
            'error',
            () => {

                img.classList.remove(
                    'is-loaded'
                );
            }
        );


        img.src =
            ruta.trim();


        if (
            img.complete
            &&
            img.naturalWidth > 0
        ) {

            img.classList.add(
                'is-loaded'
            );
        }


        return img;

    }


    // =========================================
    // BADGE
    // =========================================

    function crearBadge(
        texto,
        clase
    ) {

        const badge =
            document.createElement(
                'span'
            );


        badge.className =
            `product-card__badge ${clase}`;


        badge.textContent =
            texto;


        return badge;

    }


    // =========================================
    // PRECIOS
    // =========================================

    function formatearPrecio(
        valor
    ) {

        const numero =
            Number(
                valor
            );


        if (
            !Number.isFinite(
                numero
            )
        ) {

            return 'Precio no disponible';
        }


        return new Intl.NumberFormat(
            'es-AR',
            {
                style:
                    'currency',

                currency:
                    'ARS',

                minimumFractionDigits:
                    0,

                maximumFractionDigits:
                    2
            }
        ).format(
            numero
        );

    }


    function ocultarEstados() {

        if (
            errorState
        ) {

            errorState.classList.add(
                'hidden'
            );
        }


        if (
            emptyState
        ) {

            emptyState.classList.add(
                'hidden'
            );
        }


        if (
            noResultsState
        ) {

            noResultsState.classList.add(
                'hidden'
            );
        }

    }


    function mostrarError() {

        grid.innerHTML =
            '';


        resultCount.textContent =
            'No se pudo cargar el catálogo';


        errorState.classList.remove(
            'hidden'
        );

    }


    function mostrarErrorFiltro(
        mensaje
    ) {

        if (
            !filterError
        ) {

            return;
        }


        filterError.textContent =
            mensaje;


        filterError.classList.remove(
            'hidden'
        );

    }


    function ocultarErrorFiltro() {

        if (
            !filterError
        ) {

            return;
        }


        filterError.textContent =
            '';


        filterError.classList.add(
            'hidden'
        );

    }


    // =========================================
    // DATOS DEL COMERCIO
    // =========================================

    async function cargarDatosComercio() {

        try {

            const response =
                await fetch(
                    DATA_COMERCIO
                );


            if (
                !response.ok
            ) {

                return;
            }


            const comercio =
                await response.json();


            aplicarDatosComercio(
                comercio
            );


        } catch (error) {

            console.error(
                'No se pudieron cargar los datos del comercio:',
                error
            );
        }

    }


    function aplicarDatosComercio(
        comercio
    ) {

        if (
            typeof comercio.nombre === 'string'
            &&
            comercio.nombre.trim() !== ''
        ) {

            const nombre =
                comercio.nombre.trim();


            brandName.textContent =
                nombre;


            footerName.textContent =
                nombre;


            document.title =
                `Catálogo | ${nombre}`;
        }


        if (
            catalogLogo
            &&
            typeof comercio.logo === 'string'
            &&
            comercio.logo.trim() !== ''
        ) {

            catalogLogo.src =
                comercio.logo.trim();
        }

    }


    // =========================================
    // LOGO
    // =========================================

    function configurarLogo() {

        if (
            !catalogLogo
        ) {

            return;
        }


        catalogLogo.addEventListener(
            'load',
            () => {

                catalogLogo.classList.add(
                    'is-loaded'
                );
            }
        );


        catalogLogo.addEventListener(
            'error',
            () => {

                catalogLogo.classList.remove(
                    'is-loaded'
                );
            }
        );


        if (
            catalogLogo.complete
            &&
            catalogLogo.naturalWidth > 0
        ) {

            catalogLogo.classList.add(
                'is-loaded'
            );
        }

    }


    // =========================================
    // CUENTA
    // =========================================

    function configurarCuenta() {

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
            &&
            rol
        ) {

            texto =
                'Mi cuenta';


            ruta =
                Auth.obtenerRutaPorRol(
                    rol
                );
        }


        [
            accountLink,
            footerAccount
        ]
                .filter(Boolean)
                .forEach(
                    enlace => {

                        enlace.textContent =
                            texto;


                        enlace.href =
                            ruta;
                    }
                );

    }

})();
