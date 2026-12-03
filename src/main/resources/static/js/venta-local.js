(() => {
'use strict';
if (!Auth.requerirRol('VENDEDOR','ADMINISTRADOR')) return;
const $=id=>document.getElementById(id), api='/api/vendedor/ventas-locales';
$('volver').href=Auth.obtenerRutaPorRol(Auth.obtenerRol());
let clienteSeleccionado=null, versionClientes=0, mediosDisponibles=false;
const lineas=new Map(); let guardando=false, pendiente=null, confirmada=false, versionBusqueda=0;
const moneda=n=>Number(n).toLocaleString('es-AR',{style:'currency',currency:'ARS'});
const entero=v=>/^[0-9]+$/.test(String(v)) && Number.isSafeInteger(Number(v)) && Number(v)>0 && Number(v)<=2147483647;
const nodo=(tag,text,clase)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(clase)n.className=clase;return n;};
function calculo(producto,cantidad){
 const base=Math.round(Number(producto.precioVenta)*100);
 const efectivo=Math.round(Number(producto.precioEfectivo)*100);
 return {bruto:base*cantidad,descuento:(base-efectivo)*cantidad,neto:efectivo*cantidad,tipo:efectivo<base?'Oferta':'Sin descuento'};
}
function bloquear(){return guardando || !!pendiente || confirmada;}
const cantidadValida = linea => entero(linea.cantidad) && Number(linea.cantidad) <= linea.p.stockActual;
function actualizar(){$('lineas').replaceChildren();
for(const [id,l] of lineas){const card=nodo('div',undefined,'producto'),desc=nodo('div',undefined,'descripcion');
desc.append(nodo('strong',l.p.nombre),nodo('p','ID '+id+' · Stock: '+l.p.stockActual+' · Unitario efectivo: '+moneda(l.p.precioEfectivo)));
const valido=cantidadValida(l);
if(valido){const c=calculo(l.p,Number(l.cantidad));desc.append(nodo('p',c.tipo+': '+moneda(c.descuento/100)+' · Subtotal: '+moneda(c.neto/100)));}
else desc.append(nodo('p','Ingresá una cantidad entera entre 1 y '+l.p.stockActual));
const label=nodo('label','Cantidad');const input=nodo('input');input.id='cantidad-'+id;label.htmlFor=input.id;input.type='text';input.inputMode='numeric';input.value=l.cantidad;input.disabled=bloquear();input.setAttribute('aria-invalid',String(!valido));
input.addEventListener('input',()=>{
 l.cantidad=input.value;
 const valido=cantidadValida(l);
 input.setAttribute('aria-invalid',String(!valido));
 const c=valido?calculo(l.p,Number(l.cantidad)):null;
 desc.lastElementChild.textContent=c?c.tipo+': '+moneda(c.descuento/100)+' · Subtotal: '+moneda(c.neto/100):'Ingresá una cantidad entera entre 1 y '+l.p.stockActual;
 actualizarResumen();
});
const quitar=nodo('button','Eliminar');quitar.disabled=bloquear();quitar.onclick=()=>{lineas.delete(id);actualizar();};
card.append(desc,label,input,quitar);$('lineas').append(card);}
$('vacia').hidden=lineas.size>0;
$('confirmar').textContent=guardando?'Confirmando…':pendiente?'Reintentar confirmación':'Confirmar venta';
$('cancelar').disabled=bloquear();
 document.querySelectorAll('#busqueda input,#busqueda button,#resultados button').forEach(b=>b.disabled=bloquear());actualizarResumen();actualizarCliente();actualizarPago();}
$('busqueda').onsubmit=async event=>{event.preventDefault();if(bloquear())return;const version=++versionBusqueda;$('resultados').replaceChildren();
const id=$('idProducto').value.trim(),nombre=$('nombre').value.trim();if(id&&!entero(id)){$('estadoBusqueda').textContent='Ingresá un ID entero positivo.';return;}
$('estadoBusqueda').textContent='Buscando…';const params=new URLSearchParams();if(id)params.set('idProducto',id);if(nombre)params.set('nombre',nombre);
try{const res=await Auth.fetchAutenticado(api+'/productos?'+params);if(!res) return;const data=await res.json();if(version!==versionBusqueda||bloquear())return;if(!res.ok)throw Error(data.message||data.mensaje||'No se pudo buscar.');
$('estadoBusqueda').textContent=data.length?'Productos disponibles: '+data.length:'Sin resultados.';
let actualizarLineas = false;
for(const p of data){
 const linea = lineas.get(p.idProducto);
 if (linea) {
  linea.p = p;
  actualizarLineas = true;
 }
 const card=nodo('div',undefined,'producto'),desc=nodo('div',undefined,'descripcion');desc.append(nodo('strong',p.nombre),nodo('p','ID '+p.idProducto+' · Stock: '+p.stockActual+' · Precio: '+moneda(p.precioVenta)));
const boton=nodo('button','Agregar');boton.disabled=bloquear();boton.onclick=()=>{if(bloquear())return;const anterior=lineas.get(p.idProducto),cantidad=anterior?Number(anterior.cantidad)+1:1;
if(!entero(cantidad)||cantidad>p.stockActual){$('mensaje').textContent='La cantidad acumulada supera el stock disponible.';return;}
lineas.set(p.idProducto,{p,cantidad:String(cantidad)});$('mensaje').textContent='';actualizar();};card.append(desc,boton);$('resultados').append(card);}
if (actualizarLineas) actualizar();
}catch(e){if(version===versionBusqueda){$('resultados').replaceChildren();$('estadoBusqueda').textContent=e.message;}}};
function limpiarBorrador() {
 versionBusqueda++;
 lineas.clear();
 reiniciarCliente();
 reiniciarPago();
 $('busqueda').reset();
 $('resultados').replaceChildren();
 $('estadoBusqueda').textContent = '';
}

$('cancelar').onclick = () => {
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
   idMedioPago: Number($('medioPago').value),
   estadoPago: $('estadoPago').value,
   descripcionPago: $('descripcionPago').value.trim() || null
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
 $('descripcionPagoFinal').textContent = venta.descripcionPago || '';

 $('totalFinal').textContent = 'Total confirmado: ' + moneda(venta.total);
}

$('nueva').onclick = () => {
 confirmada = false;
 $('comprobante').hidden = true;
 $('formularioVenta').hidden = false;
 $('mensaje').textContent = '';
 actualizar();
};

function actualizarResumen(){
 let bruto=0,oferta=0,neto=0,valida=lineas.size>0;
 for(const linea of lineas.values()){
  const correcta=cantidadValida(linea);
  valida=valida&&correcta;
  if(!correcta)continue;
  const importe=calculo(linea.p,Number(linea.cantidad));
  bruto+=importe.bruto;oferta+=importe.descuento;neto+=importe.neto;
 }
 $('subtotalBruto').textContent=moneda(bruto/100);
 $('descuentoOferta').textContent=moneda(oferta/100);
 $('total').textContent='Total estimado: '+moneda(neto/100);
 $('confirmar').disabled=guardando||confirmada||!valida||(!pendiente&&!pagoValido());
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
function pagoValido(){return mediosDisponibles&&entero($('medioPago').value)&&['PAGADO','PENDIENTE'].includes($('estadoPago').value)&&($('estadoPago').value!=='PENDIENTE'||/[\p{L}\p{N}]/u.test($('descripcionPago').value.trim()));}
function actualizarPago(){
 for(const id of ['medioPago','estadoPago','descripcionPago'])$(id).disabled=bloquear()||(id==='medioPago'&&!mediosDisponibles);
 const obligatorio=$('estadoPago').value==='PENDIENTE';$('descripcionPago').required=obligatorio;
 $('labelDescripcionPago').textContent='Descripción de pago ('+(obligatorio?'obligatoria':'opcional')+')';
 $('recargarMedios').disabled=bloquear();
}
function reiniciarPago(){$('medioPago').value='';$('estadoPago').value='';$('descripcionPago').value='';}
async function cargarMedios(){
 mediosDisponibles=false;$('estadoMedios').textContent='Cargando medios de pago…';$('recargarMedios').hidden=true;
 $('medioPago').replaceChildren(nodo('option','Seleccioná un medio'));$('medioPago').firstChild.value='';actualizar();
 try{const res=await Auth.fetchAutenticado(api+'/medios-pago');if(!res)throw Error('La sesión terminó.');const data=await res.json();if(!res.ok)throw Error(data.message||'No se pudieron cargar los medios.');
 for(const medio of data){const opcion=nodo('option',medio.nombre);opcion.value=medio.idMedioPago;$('medioPago').append(opcion);}
 mediosDisponibles=data.length>0;$('estadoMedios').textContent=mediosDisponibles?'Elegí un medio de pago activo.':'No hay medios de pago activos. No se puede confirmar la venta.';
 $('recargarMedios').hidden=mediosDisponibles;
 }catch(e){$('estadoMedios').textContent=e.message;$('recargarMedios').hidden=false;}finally{actualizar();}
}
for(const id of ['medioPago','estadoPago','descripcionPago'])$(id).addEventListener('input',()=>{actualizarPago();actualizarResumen();});
$('recargarMedios').onclick=cargarMedios;
actualizar();cargarMedios();
})();
