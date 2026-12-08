const ResumenCompra = (() => {
    'use strict';

    const formato = new Intl.NumberFormat('es-AR', { style: 'currency', currency: 'ARS' });
    const centavos = importe => Math.round(Number(importe) * 100);
    const moneda = importe => formato.format(importe / 100);

    async function cotizar(carrito) {
        const lineas = await Promise.all(carrito.map(async ({ idProducto, nombre, cantidad }) => {
            const respuesta = await fetch(`/api/public/catalogo/productos/${encodeURIComponent(idProducto)}`, {
                cache: 'no-store'
            });
            if (respuesta.status === 404) throw new Error(`${nombre} ya no está a la venta. Revisá tu carrito.`);
            if (!respuesta.ok) throw new Error('No pudimos consultar los productos. Intentá nuevamente.');
            const producto = await respuesta.json();
            if (Number(cantidad) > Number(producto.stockDisponible)) {
                throw new Error(`El stock de ${producto.nombre} cambió. Revisá la cantidad en tu carrito.`);
            }
            const original = centavos(producto.precioVenta);
            const unitario = centavos(producto.precioOferta ?? producto.precioVenta);
            if (!Number.isSafeInteger(unitario) || unitario < 0) {
                throw new Error('No pudimos consultar los precios. Intentá nuevamente.');
            }
            return {
                idProducto, nombre: producto.nombre, cantidad, original, unitario,
                descuento: producto.porcentajeDescuentoOferta, importe: unitario * cantidad
            };
        }));
        return { lineas, total: lineas.reduce((suma, linea) => suma + linea.importe, 0) };
    }

    return { centavos, moneda, cotizar };
})();
