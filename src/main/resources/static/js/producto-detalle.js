(() => {

    'use strict';


    const API_PRODUCTOS =
        '/api/public/catalogo/productos';


    const loading =
        document.getElementById(
            'detail-loading'
        );


    const errorState =
        document.getElementById(
            'detail-error'
        );


    const content =
        document.getElementById(
            'detail-content'
        );


    const name =
        document.getElementById(
            'detail-name'
        );


    const description =
        document.getElementById(
            'detail-description'
        );


    const price =
        document.getElementById(
            'detail-price'
        );


    const originalPrice =
        document.getElementById(
            'detail-price-original'
        );


    const offerBadge =
        document.getElementById(
            'detail-offer-badge'
        );


    const availability =
        document.getElementById(
            'detail-availability'
        );


    const meta =
        document.getElementById(
            'detail-meta'
        );


    const mainImage =
        document.getElementById(
            'detail-main-image'
        );


    const thumbnails =
        document.getElementById(
            'detail-thumbnails'
        );


    const stockNote =
        document.getElementById(
            'detail-stock-note'
        );


    const cartForm =
        document.getElementById(
            'detail-cart-form'
        );


    const quantityInput =
        document.getElementById(
            'detail-quantity'
        );


    const addCartButton =
        document.getElementById(
            'detail-add-cart'
        );


    const cartMessage =
        document.getElementById(
            'detail-cart-message'
        );


    let productoActual =
        null;


    const accountLink =
        document.getElementById(
            'detail-account-link'
        );

    configurarCarrito();

    iniciar();


    // =========================================
    // INICIO
    // =========================================

    async function iniciar() {
        configurarCuenta();

        const parametros = new URLSearchParams(window.location.search);
        const idProducto = convertirId(parametros.get('id'));
        if (idProducto) {
            await cargarProducto(idProducto);
        } else {
            mostrarError();
        }
    }


    function convertirId(
        valor
    ) {

        const numero =
            Number(
                valor
            );


        if (
            !Number.isInteger(
                numero
            )
            ||
            numero <= 0
        ) {

            return null;
        }


        return numero;

    }


    async function cargarProducto(
        idProducto
    ) {

        mostrarCargando();


        try {

            const response =
                await fetch(
                    `${API_PRODUCTOS}/${idProducto}`,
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

                mostrarError();

                return null;
            }


            const producto =
                await response.json();


            renderizar(
                producto
            );


            return producto;


        } catch (error) {

            console.error(
                'Error al cargar detalle:',
                error
            );


            mostrarError();


            return null;
        }

    }


    function renderizar(
        producto
    ) {

        productoActual =
            producto;


        name.textContent =
            producto.nombre
            ||
            'Producto';


        document.title =
            `${producto.nombre || 'Producto'} | Todo Descartables`;


        description.textContent =
            producto.descripcion
                &&
                producto.descripcion.trim() !== ''
                ? producto.descripcion
                : 'Sin descripción disponible.';


        renderizarMeta(
            producto
        );


        renderizarPrecio(
            producto
        );


        renderizarDisponibilidad(
            producto
        );


        renderizarImagenes(
            producto.imagenes,
            producto.nombre
        );


        configurarControlesCarrito(
            producto
        );


        loading.classList.add(
            'hidden'
        );


        errorState.classList.add(
            'hidden'
        );


        content.classList.remove(
            'hidden'
        );
    }


    function renderizarMeta(
        producto
    ) {

        const partes =
            [];


        if (
            producto.categoria
        ) {

            partes.push(
                producto.categoria
            );
        }


        if (
            producto.marca
        ) {

            partes.push(
                producto.marca
            );
        }


        meta.textContent =
            partes.join(
                ' · '
            );

    }


    // =========================================
    // PRECIO
    // =========================================

    function renderizarPrecio(
        producto
    ) {

        if (
            producto.enOferta
            &&
            producto.precioOferta != null
        ) {

            offerBadge.textContent =
                `${formatearPorcentaje(
                    producto.porcentajeDescuentoOferta
                )} de descuento`;


            offerBadge.classList.remove(
                'hidden'
            );


            originalPrice.textContent =
                formatearPrecio(
                    producto.precioVenta
                );


            originalPrice.classList.remove(
                'hidden'
            );


            price.textContent =
                formatearPrecio(
                    producto.precioOferta
                );


            return;
        }


        offerBadge.classList.add(
            'hidden'
        );


        originalPrice.classList.add(
            'hidden'
        );


        price.textContent =
            formatearPrecio(
                producto.precioVenta
            );

    }


    // =========================================
    // DISPONIBILIDAD
    // =========================================

    function renderizarDisponibilidad(
        producto
    ) {

        if (
            producto.disponible
        ) {

            availability.textContent =
                'Disponible';


            availability.classList.remove(
                'product-info__availability--out'
            );


            stockNote.textContent =
                `Stock disponible: ${producto.stockDisponible
                } unidades.`;

        } else {

            availability.textContent =
                'Sin stock';


            availability.classList.add(
                'product-info__availability--out'
            );


            stockNote.textContent =
                'Este producto no tiene stock disponible actualmente.';
        }

    }


    function renderizarImagenes(
        imagenes,
        nombreProducto
    ) {

        thumbnails.innerHTML =
            '';


        mainImage.classList.remove(
            'is-loaded'
        );


        mainImage.removeAttribute(
            'src'
        );


        mainImage.alt =
            '';


        if (
            !Array.isArray(
                imagenes
            )
            ||
            imagenes.length === 0
        ) {

            thumbnails.classList.add(
                'hidden'
            );


            return;
        }


        cambiarImagenPrincipal(
            imagenes[0].urlImagen,
            nombreProducto
        );


        if (
            imagenes.length === 1
        ) {

            thumbnails.classList.add(
                'hidden'
            );


            return;
        }


        imagenes.forEach(
            (imagen, indice) => {

                const button =
                    document.createElement(
                        'button'
                    );


                button.type =
                    'button';


                button.className =
                    'product-gallery__thumbnail';


                if (
                    indice === 0
                ) {

                    button.classList.add(
                        'is-active'
                    );
                }


                const img =
                    document.createElement(
                        'img'
                    );


                img.src =
                    imagen.urlImagen;


                img.alt =
                    `Imagen ${indice + 1} de ${nombreProducto || 'producto'}`;


                button.appendChild(
                    img
                );


                button.addEventListener(
                    'click',
                    () => {

                        cambiarImagenPrincipal(
                            imagen.urlImagen,
                            nombreProducto
                        );


                        document
                            .querySelectorAll(
                                '.product-gallery__thumbnail'
                            )
                            .forEach(
                                thumbnail =>

                                    thumbnail.classList.remove(
                                        'is-active'
                                    )
                            );


                        button.classList.add(
                            'is-active'
                        );
                    }
                );


                thumbnails.appendChild(
                    button
                );
            }
        );


        thumbnails.classList.remove(
            'hidden'
        );

    }


    function cambiarImagenPrincipal(
        ruta,
        nombreProducto
    ) {

        mainImage.classList.remove(
            'is-loaded'
        );


        mainImage.onload =
            () => {

                mainImage.classList.add(
                    'is-loaded'
                );
            };


        mainImage.onerror =
            () => {

                mainImage.classList.remove(
                    'is-loaded'
                );
            };


        mainImage.alt =
            `Imagen de ${nombreProducto || 'producto'}`;


        mainImage.src =
            ruta;

    }


    function mostrarCargando() {

        loading.classList.remove(
            'hidden'
        );


        errorState.classList.add(
            'hidden'
        );

    }


    function mostrarError() {

        productoActual =
            null;

        loading.classList.add(
            'hidden'
        );


        content.classList.add(
            'hidden'
        );


        errorState.classList.remove(
            'hidden'
        );

    }

    // =========================================
    // CARRITO
    // =========================================

    function configurarCarrito() {

        if (
            !cartForm
        ) {

            return;
        }


        cartForm.addEventListener(
            'submit',
            event => {

                event.preventDefault();


                agregarAlCarrito();
            }
        );
    }


    function configurarControlesCarrito(
        producto
    ) {

        ocultarMensajeCarrito();


        quantityInput.value =
            '1';


        const stock =
            Number(
                producto.stockDisponible
            );


        if (
            !producto.disponible
            ||
            !Number.isInteger(stock)
            ||
            stock <= 0
        ) {

            quantityInput.disabled =
                true;


            addCartButton.disabled =
                true;


            quantityInput.removeAttribute(
                'max'
            );


            return;
        }


        quantityInput.disabled =
            false;


        addCartButton.disabled =
            false;


        quantityInput.max =
            String(
                stock
            );
    }


    function agregarAlCarrito() {

        ocultarMensajeCarrito();


        if (
            !productoActual
        ) {

            mostrarMensajeCarrito(
                'No hay un producto válido seleccionado.',
                'error'
            );


            return;
        }


        if (
            typeof Carrito
            ===
            'undefined'
        ) {

            mostrarMensajeCarrito(
                'No se pudo cargar el carrito.',
                'error'
            );


            return;
        }


        const valorCantidad =
            quantityInput.value.trim();


        if (
            valorCantidad === ''
        ) {

            mostrarMensajeCarrito(
                'Debe ingresar una cantidad.',
                'error'
            );


            return;
        }


        if (
            !/^\d+$/.test(
                valorCantidad
            )
        ) {

            mostrarMensajeCarrito(
                'La cantidad debe ser un número entero.',
                'error'
            );


            return;
        }


        const cantidad =
            Number(
                valorCantidad
            );


        try {

            const item =
                Carrito.agregarProducto(
                    productoActual,
                    cantidad
                );


            mostrarMensajeCarrito(
                `${item.nombre} se agregó correctamente al carrito.`,
                'success'
            );


            quantityInput.value =
                '1';


        } catch (error) {

            mostrarMensajeCarrito(
                error.message
                ||
                'No se pudo agregar el producto al carrito.',
                'error'
            );
        }
    }


    function mostrarMensajeCarrito(
        mensaje,
        tipo
    ) {

        cartMessage.textContent =
            mensaje;


        cartMessage.classList.remove(
            'hidden',
            'product-cart__message--success',
            'product-cart__message--error'
        );


        if (
            tipo === 'success'
        ) {

            cartMessage.classList.add(
                'product-cart__message--success'
            );


        } else {

            cartMessage.classList.add(
                'product-cart__message--error'
            );
        }
    }


    function ocultarMensajeCarrito() {

        cartMessage.textContent =
            '';


        cartMessage.classList.add(
            'hidden'
        );


        cartMessage.classList.remove(
            'product-cart__message--success',
            'product-cart__message--error'
        );
    }

    // =========================================
    // FORMATO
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


    function formatearPorcentaje(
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

            return '';
        }


        return Number.isInteger(
            numero
        )
            ? `${numero}%`
            : `${numero.toLocaleString(
                'es-AR'
            )}%`;

    }


    // =========================================
    // CUENTA
    // =========================================

    function configurarCuenta() {

        if (
            typeof Auth === 'undefined'
            ||
            !accountLink
        ) {

            return;
        }


        const token =
            Auth.obtenerToken();


        const rol =
            Auth.obtenerRol();


        if (
            token
            &&
            rol
        ) {

            accountLink.textContent =
                'Mi cuenta';


            accountLink.href =
                Auth.obtenerRutaPorRol(
                    rol
                );
        }

    }

})();