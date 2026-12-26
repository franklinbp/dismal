# MVP de telefonía física en Ecuador

La tienda pública y la caja web usan la API de Dismal. Cada variante vendible se registra como un producto con su propio SKU. Registra marca, modelo, color y capacidad de almacenamiento. Crea una ficha por combinación de color y capacidad, con SKU, foto, precio y disponibilidad propios. Completa los campos de color y capacidad de las fichas existentes cuando tengas los datos confirmados. El catálogo publica el producto físico al guardarlo, incluso con cero unidades. La tienda muestra la imagen, el precio en USD y el estado de disponibilidad. Un producto sin stock conserva su ficha y se puede consultar. La compra en línea se habilita al haber stock. El sitio abierto actualiza el catálogo cada minuto mientras está visible y al regresar a la pestaña.

## Migraciones

- V23 agregó campos comerciales físicos y datos de envío.
- V24 clasificó los productos digitales existentes.
- V25 desactivó las listas de Perú, los mercados extranjeros y las cuentas de Perú o PEN. Conservó los datos históricos.
- V26 agregó el control de existencias por unidad serializada.
- V27 agrega modelo, variante, modalidad de entrega, operador de retiro, clave de reintento web, IMEI secundario cifrado y marcas de consumo de stock. Los pedidos previos se consideran envíos. Los accesorios de pedidos previos ya pagados se siguen descontando al despachar.

- V28 agrega color y capacidad de almacenamiento como campos opcionales por SKU.

## Operación

1. Crea un iPhone, Samsung o accesorio desde Productos. Indica SKU, marca, nombre de la variante, imagen y precio en USD. Elige control por unidad para teléfonos y por cantidad para accesorios.
2. Carga los equipos desde Existencias físicas. Ingresa una unidad por línea y separa los dos IMEI por coma si corresponde. La unidad se asigna a una venta al confirmar el pago o la venta de caja.
3. Haz un pedido web con transferencia o crédito aprobado. La API reserva el stock. En una venta de caja se descuenta al confirmar. Un pedido impago libera la reserva al cancelar o tras 24 horas por defecto. Se conserva la reserva durante la revisión de un comprobante.
4. En Pedidos web aprueba el pago, marca el pedido listo y confirma el retiro o registra transportista y guía. Escanea una serie o IMEI por equipo para comprobar que coincida con la unidad asignada. Para un envío, confirma la entrega después del despacho.

## Aceptación pendiente en el entorno de lanzamiento

- Crear una variante desde el panel y comprobar que la tienda obtiene el SKU, precio y stock desde la API real.
- Disputar la última unidad con dos sesiones paralelas, una de caja y otra web. Repetir con un teléfono y un accesorio. Debe prosperar una sola operación y las existencias deben cuadrar.
- Cancelar y vencer pedidos pendientes. Reintentar la misma solicitud y comprobar que no se duplica la reserva.
- Verificar retiro y envío, el registro del operador y la trazabilidad entre el equipo físico entregado y el IMEI asignado.
- Rechazar precios, pagos y direcciones fuera de Ecuador. Probar credenciales con rol de cliente e invitado para confirmar que los IMEI solo son visibles al personal autorizado.

## Decisiones abiertas

- Facturación electrónica, proveedor, tratamiento tributario e integración con el SRI.
- Cuentas de transferencia, pasarela si corresponde, política de reembolsos y verificación de pagos.
- Dirección, horario y comunicación al cliente para el retiro. Cobertura, tarifa y transportista para envíos.
- Dominios, CORS, conexión de la tienda a la API, PostgreSQL y ventana para aplicar V27. Probar las migraciones con una copia representativa antes de desplegar.
- El escritorio consume productos y stock mediante la API existente, Android mantiene un modelo local, y WooCommerce tiene su propio puente. Revalidar sincronización, fuentes de pedidos e inventario antes de habilitarlos para el lanzamiento. Conservar los datos y rutas administrativas heredadas que todavía usan esos clientes o los reportes históricos.
