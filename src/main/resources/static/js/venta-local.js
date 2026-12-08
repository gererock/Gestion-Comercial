(() => {
'use strict';
if (!Auth.requerirRol('VENDEDOR','ADMINISTRADOR')) return;
const $=id=>document.getElementById(id), api='/api/vendedor/ventas-locales';
$('volver').href=Auth.obtenerRutaPorRol(Auth.obtenerRol());
let clienteSeleccionado=null, versionClientes=0, mediosDisponibles=false;
const lineas=new Map(); let guardando=false, pendiente=null, confirmada=false, versionBusqueda=0;
const entero=v=>/^[0-9]+$/.test(String(v)) && Number.isSafeInteger(Number(v)) && Number(v)>0 && Number(v)<=2147483647;
const nodo=(tag,text,clase)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(clase)n.className=clase;return n;};
const formatoMoneda = new Intl.NumberFormat('es-AR', {style:'currency',currency:'ARS'});
const formatoDescuento = new Intl.NumberFormat('es-AR', {maximumFractionDigits:2});
const moneda = importe => formatoMoneda.format(Number(importe));
const centavos = importe => BigInt(Math.round(Number(importe) * 100));

function monedaCentavos(importe) {
 const fraccion = String(importe % 100n).padStart(2,'0');
 return formatoMoneda.formatToParts(importe / 100n)
  .map(parte => parte.type === 'fraction' ? fraccion : parte.value).join('');
}

function calculo(producto, cantidad) {
 const unidades = BigInt(cantidad);
 const bruto = centavos(producto.precioVenta) * unidades;
 const neto = centavos(producto.precioEfectivo) * unidades;
 return {bruto, descuento:bruto - neto, neto};
}

function mostrarPrecios(producto) {
 const precios = nodo('div', undefined, 'venta-precios');
 const original = centavos(producto.precioVenta);
 const efectivo = centavos(producto.precioEfectivo);
 const ahorro = original - efectivo;
 if (ahorro > 0n) {
  const anterior = nodo('del', monedaCentavos(original), 'venta-precio-original');
  anterior.setAttribute('aria-label', 'Precio original: ' + anterior.textContent);
  const porcentaje = Number(ahorro) * 100 / Number(original);
  const etiqueta = porcentaje < 0.01 ? '< 0,01 %' : '−' + formatoDescuento.format(porcentaje) + ' %';
  precios.append(anterior, nodo('span', etiqueta, 'venta-oferta'));
 }
 precios.append(nodo('strong', monedaCentavos(efectivo), 'venta-precio-final'));
 if (ahorro > 0n) {
  precios.append(nodo('span', 'Ahorro por unidad: ' + monedaCentavos(ahorro), 'venta-ahorro'));
 }
 return precios;
}
function bloquear(){return guardando || !!pendiente || confirmada;}
const cantidadValida = linea => entero(linea.cantidad) && Number(linea.cantidad) <= linea.p.stockActual;
function crearLinea(id, linea) {
 const {p: producto} = linea;
 const card = nodo('article', undefined, 'producto venta-linea');
 const descripcion = nodo('div', undefined, 'descripcion');
 descripcion.append(nodo('strong', producto.nombre),
  nodo('p', 'ID ' + id + ' · Stock: ' + producto.stockActual, 'producto-meta'),
  nodo('p', 'Precio unitario', 'producto-meta'), mostrarPrecios(producto));

 const cantidad = nodo('div', undefined, 'venta-cantidad');
 const label = nodo('label', 'Cantidad');
 const input = nodo('input');
 input.id = 'cantidad-' + id;
 label.htmlFor = input.id;
 input.type = 'number';
 input.inputMode = 'numeric';
 input.min = '1';
 input.max = String(Math.min(producto.stockActual, 2147483647));
 input.step = '1';
 input.value = linea.cantidad;
 input.disabled = bloquear();
 input.setAttribute('aria-label', 'Cantidad de ' + producto.nombre);
 input.setAttribute('aria-describedby', 'error-cantidad-' + id);

 const pasos = nodo('div', undefined, 'venta-pasos');
 const menos = nodo('button', '−', 'venta-secundario');
 const mas = nodo('button', '+', 'venta-secundario');
 menos.type = mas.type = 'button';
 menos.disabled = mas.disabled = bloquear();
 menos.setAttribute('aria-label', 'Disminuir cantidad de ' + producto.nombre);
 mas.setAttribute('aria-label', 'Aumentar cantidad de ' + producto.nombre);
 pasos.append(menos, input, mas);
 cantidad.append(label, pasos);

 const pie = nodo('div', undefined, 'venta-linea-pie');
 const subtotal = nodo('p', undefined, 'venta-columna-subtotal');
 const importe = nodo('strong');
 subtotal.append('Subtotal ', importe);
 const quitar = nodo('button', 'Quitar', 'venta-quitar');
 quitar.type = 'button';
 quitar.disabled = bloquear();
 quitar.setAttribute('aria-label', 'Quitar ' + producto.nombre);
 quitar.onclick = () => {
  const siguiente = card.nextElementSibling || card.previousElementSibling;
  const inputSiguiente = siguiente?.querySelector('input')?.id;
  lineas.delete(id);
  actualizar();
  ($(inputSiguiente) || $('nombre')).focus();
 };
 pie.append(subtotal, quitar);
 const error = nodo('p', undefined, 'venta-error');
 error.id = 'error-cantidad-' + id;
 card.append(descripcion, cantidad, pie, error);

 function pintarCantidad() {
  const valido = cantidadValida(linea);
  const unidades = Number(linea.cantidad);
  input.setAttribute('aria-invalid', String(!valido));
  menos.setAttribute('aria-disabled', String(!valido || unidades <= 1));
  mas.setAttribute('aria-disabled', String(!valido || unidades >= Number(input.max)));
  importe.textContent = valido ? monedaCentavos(calculo(producto, unidades).neto) : '—';
  error.hidden = valido;
  error.textContent = valido ? '' : producto.stockActual > 0
   ? 'Ingresá una cantidad entera entre 1 y ' + producto.stockActual + '.'
   : 'Ya no hay stock disponible para este producto.';
 }

 function cambiarCantidad(valor) {
  linea.cantidad = String(valor);
  pintarCantidad();
  actualizarResumen();
 }
 input.addEventListener('input', () => cambiarCantidad(input.value));
 for (const [boton, paso] of [[menos, -1], [mas, 1]]) {
  boton.onclick = () => {
   if (bloquear() || boton.getAttribute('aria-disabled') === 'true') return;
   input.value = Number(linea.cantidad) + paso;
   cambiarCantidad(input.value);
  };
 }
 pintarCantidad();
 return card;
}

function actualizar() {
 $('lineas').replaceChildren(...Array.from(lineas, ([id, linea]) => crearLinea(id, linea)));
 $('vacia').hidden = lineas.size > 0;
 $('confirmar').textContent = guardando ? 'Confirmando…' : pendiente ? 'Reintentar confirmación' : 'Confirmar venta';
 $('cancelar').disabled = bloquear();
 document.querySelectorAll('#busqueda input,#busqueda button,#resultados button')
  .forEach(boton => boton.disabled = bloquear());
 actualizarResumen();
 actualizarCliente();
 actualizarPago();
}

$('busqueda').onsubmit = async event => {
 event.preventDefault();
 if (bloquear()) return;
 const version = ++versionBusqueda;
 const resultados = $('resultados');
 const estado = $('estadoBusqueda');
 resultados.replaceChildren();
 const id = $('idProducto').value.trim();
 const nombre = $('nombre').value.trim();
 if (id && !entero(id)) {
  estado.textContent = 'Ingresá un ID entero positivo.';
  return;
 }

 estado.textContent = 'Buscando…';
 const parametros = new URLSearchParams();
 if (id) parametros.set('idProducto', id);
 if (nombre) parametros.set('nombre', nombre);
 try {
  const respuesta = await Auth.fetchAutenticado(api + '/productos?' + parametros);
  if (!respuesta) return;
  const productos = await respuesta.json();
  if (version !== versionBusqueda || bloquear()) return;
  if (!respuesta.ok) throw Error(productos.message || productos.mensaje || 'No se pudo buscar.');

  estado.textContent = productos.length ? 'Productos disponibles: ' + productos.length : 'Sin resultados.';
  let cambioStockOPrecio = false;
  for (const producto of productos) {
   const linea = lineas.get(producto.idProducto);
   if (linea) {
    linea.p = producto;
    cambioStockOPrecio = true;
   }
   const card = nodo('article', undefined, 'producto');
   const desc = nodo('div', undefined, 'descripcion');
   desc.append(nodo('strong', producto.nombre),
    nodo('p', 'ID ' + producto.idProducto + ' · Stock: ' + producto.stockActual, 'producto-meta'),
    mostrarPrecios(producto));
   const boton = nodo('button', 'Agregar');
   boton.type = 'button';
   boton.onclick = () => agregarProducto(producto);
   card.append(desc, boton);
   resultados.append(card);
  }
  if (cambioStockOPrecio) actualizar();
  Experiencia.mostrarEnPantalla('#estadoBusqueda');
 } catch (error) {
  if (version !== versionBusqueda) return;
  resultados.replaceChildren();
  estado.textContent = error.message;
 }
};

function agregarProducto(producto) {
 if (bloquear()) return;
 const anterior = lineas.get(producto.idProducto);
 if (anterior && !cantidadValida(anterior)) {
  $('mensaje').textContent = 'Revisá la cantidad del producto antes de agregar más unidades.';
  return;
 }
 const cantidad = anterior ? Number(anterior.cantidad) + 1 : 1;
 if (!entero(cantidad) || cantidad > producto.stockActual) {
  $('mensaje').textContent = 'La cantidad acumulada supera el stock disponible.';
  return;
 }
 lineas.set(producto.idProducto, {p:producto,cantidad:String(cantidad)});
 $('mensaje').textContent = '';
 actualizar();
}
function limpiarBorrador() {
 versionBusqueda++;
 lineas.clear();
 reiniciarCliente();
 reiniciarPago();
 $('busqueda').reset();
 $('resultados').replaceChildren();
 $('estadoBusqueda').textContent = '';
}

$('cancelar').onclick = async () => {
 if (bloquear()) return;
 if ((lineas.size || clienteSeleccionado || $('medioPago').value) && !await Experiencia.confirmar({
  titulo: 'Descartar venta',
  mensaje: 'Se quitarán los productos, el cliente y el medio de pago de este borrador.',
  aceptar: 'Descartar venta',
  destructiva: true
 })) return;
 if (bloquear()) return;
 limpiarBorrador();
 $('mensaje').textContent = 'Venta cancelada. No se guardaron cambios.';
 actualizar();
};

$('confirmar').onclick = async () => {
 if (guardando || confirmada) return;
 if (!pendiente) {
  if (!lineas.size || ![...lineas.values()].every(cantidadValida) || !pagoValido()) return;
  pendiente = {
   items: [...lineas].map(([idProducto, linea]) => ({ idProducto, cantidad: Number(linea.cantidad) })),
   claveOperacion: crypto.randomUUID(),
   idCliente: clienteSeleccionado?.idCliente ?? null,
   idMedioPago: Number($('medioPago').value)
  };
 }

 guardando = true;
 $('mensaje').textContent = '';
 actualizar();
 try {
  const respuesta = await Auth.fetchAutenticado(api, {
   method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(pendiente)
  });
  if (!respuesta) throw new Error('La sesión terminó.');
  if (!respuesta.ok) {
   if ([400, 403, 404, 409, 422].includes(respuesta.status)) pendiente = null;
   const error = await respuesta.json().catch(() => null);
   throw new Error(error?.message || error?.mensaje || 'No se pudo registrar la venta.');
  }

  const venta = await respuesta.json().catch(() => null);
  if (!venta?.idPedido || !venta.numeroPedido || !Array.isArray(venta.items) || !venta.medioPago) {
   throw new Error('El servidor no devolvió el comprobante de la venta.');
  }
  mostrarComprobante(venta);
  pendiente = null;
  confirmada = true;
  limpiarBorrador();
  $('formularioVenta').hidden = true;
  $('comprobante').hidden = false;
  $('tituloComprobante').focus();
  $('mensaje').textContent = 'Venta registrada correctamente.';
 } catch (error) {
  $('mensaje').textContent = error.message
   + (pendiente ? ' Reintentá con la misma operación para consultar o completar su resultado.' : '');
 } finally {
  guardando = false;
  actualizar();
 }
};

function mostrarComprobante(venta) {
 $('numero').textContent = 'Número interno: ' + venta.numeroPedido;
 $('detalleFinal').replaceChildren();
 for (const item of venta.items) $('detalleFinal').append(nodo('p', item.nombre + ' × ' + item.cantidad
  + ' · Precio base: ' + moneda(item.precioUnitario) + ' · Descuento: ' + moneda(item.descuentoAplicado)
  + ' · Subtotal: ' + moneda(item.subtotal)));
 if (Number(venta.descuentoMayorista) > 0) $('detalleFinal').append(nodo('p', 'Descuento mayorista registrado: ' + moneda(venta.descuentoMayorista)));
 if (Number(venta.descuentoCliente) > 0) $('detalleFinal').append(nodo('p', 'Descuento de cliente registrado: ' + moneda(venta.descuentoCliente)));
 $('clienteFinal').textContent = venta.cliente
  ? 'Cliente: ' + [venta.cliente.nombre, venta.cliente.apellido].filter(Boolean).join(' ') : 'Consumidor final';
 $('pagoFinal').textContent = 'Medio: ' + venta.medioPago.nombre + ' · Estado: ' + venta.estadoPago;

 $('totalFinal').textContent = 'Total confirmado: ' + moneda(venta.total);
}

$('nueva').onclick = () => {
 confirmada = false;
 $('comprobante').hidden = true;
 $('formularioVenta').hidden = false;
 $('mensaje').textContent = '';
 actualizar();
 $('nombre').focus();
};

function actualizarResumen(){
 let bruto=0n,oferta=0n,neto=0n,valida=true;
 for(const linea of lineas.values()){
  const correcta=cantidadValida(linea);
  valida=valida&&correcta;
  if(!correcta)continue;
  const importe=calculo(linea.p,Number(linea.cantidad));
  bruto+=importe.bruto;oferta+=importe.descuento;neto+=importe.neto;
 }
 $('subtotalBruto').textContent=valida ? monedaCentavos(bruto) : '—';
 $('descuentoOferta').textContent=valida ? monedaCentavos(oferta) : '—';
 $('importeTotal').textContent=valida ? monedaCentavos(neto) : '—';
 $('confirmar').disabled=guardando||confirmada||!lineas.size||!valida||(!pendiente&&!pagoValido());
}
function actualizarCliente(){
 const contenedor=$('clienteSeleccionado');contenedor.replaceChildren();
 if(!clienteSeleccionado)contenedor.textContent='Consumidor final';
 else{
  const c=clienteSeleccionado;
  contenedor.append(nodo('strong',[c.nombre,c.apellido].filter(Boolean).join(' ')));
  for(const [etiqueta,valor]of [['DNI',c.dni],['Teléfono',c.telefono],['Correo',c.correo]]){
   if(valor)contenedor.append(nodo('p',etiqueta+': '+valor));
  }

 }
 $('buscarCliente').textContent=clienteSeleccionado?'Cambiar cliente':'Buscar cliente';
 $('buscarCliente').disabled=bloquear();$('quitarCliente').hidden=!clienteSeleccionado;$('quitarCliente').disabled=bloquear();
 document.querySelectorAll('#busquedaClientes input,#busquedaClientes button').forEach(n=>n.disabled=bloquear());
 document.querySelectorAll('#resultadosClientes button').forEach(n=>n.disabled=bloquear()||n.dataset.activo!=='true');
}
function cerrarBuscadorCliente(){
 versionClientes++;$('buscadorCliente').hidden=true;$('buscarCliente').setAttribute('aria-expanded','false');
 $('resultadosClientes').replaceChildren();$('estadoClientes').textContent='';
}
function reiniciarCliente(){
 clienteSeleccionado=null;cerrarBuscadorCliente();$('consultaCliente').value='';
}
$('buscarCliente').onclick=()=>{
 if(bloquear())return;
 $('buscadorCliente').hidden=false;$('buscarCliente').setAttribute('aria-expanded','true');$('consultaCliente').focus();
};
$('quitarCliente').onclick=()=>{if(bloquear())return;reiniciarCliente();actualizar();};
$('busquedaClientes').onsubmit=async event=>{
 event.preventDefault();if(bloquear())return;
 const version=++versionClientes,valor=$('consultaCliente').value;
 $('resultadosClientes').replaceChildren();
 if(valor.length>0&&(!valor.trim()||!/[\p{L}\p{N}]/u.test(valor))){
  $('estadoClientes').textContent='Ingresá una búsqueda con letras o números.';return;
 }
 $('estadoClientes').textContent='Buscando clientes…';
 const params=new URLSearchParams();if(valor)params.set('busqueda',valor);
 try{
  const respuesta=await Auth.fetchAutenticado('/api/vendedor/clientes?'+params);
  if(!respuesta)return;
  const clientes=await respuesta.json();if(version!==versionClientes)return;
  if(!respuesta.ok)throw Error(clientes.message||'No se pudieron buscar los clientes.');
  $('estadoClientes').textContent=clientes.length?'Clientes encontrados: '+clientes.length:'No se encontraron clientes';
  for(const c of clientes){
   const card=nodo('div',undefined,'producto'),descripcion=nodo('div',undefined,'descripcion');
   descripcion.append(nodo('strong',[c.nombre,c.apellido].filter(Boolean).join(' ')));
   for(const [etiqueta,valor]of [['DNI',c.dni],['Teléfono',c.telefono],['Correo',c.correo]]){
    if(valor)descripcion.append(nodo('p',etiqueta+': '+valor));
   }

   if(!c.estado)descripcion.append(nodo('p','Cliente inactivo','inactivo'));
   const seleccionar=nodo('button',c.estado?'Seleccionar cliente':'Cliente inactivo');seleccionar.type='button';
   seleccionar.dataset.activo=String(c.estado===true);seleccionar.disabled=c.estado!==true||bloquear();
   seleccionar.onclick=()=>{if(bloquear()||c.estado!==true)return;clienteSeleccionado=c;cerrarBuscadorCliente();actualizar();};
   card.append(descripcion,seleccionar);$('resultadosClientes').append(card);
  }
 }catch(error){if(version===versionClientes){$('resultadosClientes').replaceChildren();$('estadoClientes').textContent=error.message;}}
};
function pagoValido(){return mediosDisponibles&&entero($('medioPago').value);}
function actualizarPago(){
 $('medioPago').disabled=bloquear()||!mediosDisponibles;
 $('recargarMedios').disabled=bloquear();
}
function reiniciarPago(){$('medioPago').value='';}
async function cargarMedios(){
 mediosDisponibles=false;$('estadoMedios').textContent='Cargando medios de pago…';$('recargarMedios').hidden=true;
 $('medioPago').replaceChildren(nodo('option','Seleccioná un medio'));$('medioPago').firstChild.value='';actualizar();
 try{const res=await Auth.fetchAutenticado(api+'/medios-pago');if(!res)throw Error('La sesión terminó.');const data=await res.json();if(!res.ok)throw Error(data.message||'No se pudieron cargar los medios.');
 for(const medio of data){const opcion=nodo('option',medio.nombre);opcion.value=medio.idMedioPago;$('medioPago').append(opcion);}
 mediosDisponibles=data.length>0;$('estadoMedios').textContent=mediosDisponibles?'Elegí un medio de pago activo.':'No hay medios de pago activos. No se puede confirmar la venta.';
 $('recargarMedios').hidden=mediosDisponibles;
 }catch(e){$('estadoMedios').textContent=e.message;$('recargarMedios').hidden=false;}finally{actualizar();}
}
$('medioPago').addEventListener('change', actualizarResumen);
$('recargarMedios').onclick=cargarMedios;
actualizar();cargarMedios();
})();
