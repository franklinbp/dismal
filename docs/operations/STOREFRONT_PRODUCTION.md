# Produccion de Dismal Ecuador

## Arquitectura

```text
dismal.vip / www.dismal.vip -> panel administrativo en el VPS
api.dismal.vip              -> API Spring Boot en el VPS
dismalec.com                -> tienda publica en hosting compartido
```

Dismal vende teléfonos y accesorios en Ecuador, con precios en USD. Usa PostgreSQL en una red privada de Compose. El panel consulta su API por esa red y Traefik publica los dominios de Dismal.

El catalogo publico conserva visibles los productos sin stock para informar al cliente, pero el backend impide vender cantidades que no estan disponibles.

## Variables del VPS

```env
CORS_ALLOWED_ORIGINS=https://dismalec.com,https://www.dismalec.com,https://dismal.vip,https://www.dismal.vip
ACCOUNT_EC_STOREFRONT_URL=https://dismalec.com
DISMAL_CRM_WHATSAPP_ID_BY_COUNTRY=EC:34
```


## Actualizar el VPS

Antes de actualizar, confirme que esta en `~/dismal`, que los puertos publicados son `9002` y `6002`, y que las variables secretas permanecen en `.env`.

```bash
cd ~/dismal
mkdir -p ~/backups/dismal
docker compose exec -T db pg_dump -U dismal -d dismal_db | gzip > ~/backups/dismal/dismal-before-update.sql.gz
git pull --ff-only
docker compose -f docker-compose.yml -f config/easypanel/docker-compose.override.yml up -d --build backend web
docker compose ps
curl -sS http://127.0.0.1:9002/actuator/health
docker compose exec -T web sh -lc 'echo "$BASE_API_URL"; getent hosts backend'
```

La respuesta de salud debe indicar `UP`; el contenedor web debe mostrar `http://backend:8080`. Los puertos locales se pueden ajustar con `DISMAL_API_HOST_PORT` y `DISMAL_ADMIN_HOST_PORT`. Conserva el proyecto y volumen existentes de Compose. Para una base nueva, restaura primero una copia PostgreSQL compatible de Dismal porque V1 no genera las tablas iniciales.

## Publicar la tienda en el hosting compartido

Compile fuera del hosting:

```bash
cd apps/storefront
npm install
npm run build:ec
npm run verify:build
```

Suba el contenido de `apps/storefront/dist/ecuador/` al document root de `dismalec.com`, incluyendo `.htaccess`. No suba la carpeta `ecuador` como un nivel adicional.

## Verificacion posterior

- Iniciar sesion en `https://dismal.vip` y confirmar que el catálogo y las cuentas pertenecen a Dismal.
- Crear o editar un producto fisico con SKU, marca y stock.
- Confirmar que el producto aparece en `https://dismalec.com`, incluso con disponibilidad cero.
- Confirmar que un pedido para envío exige dirección y que el retiro en local permite continuar sin ella.
- Confirmar que una solicitud con pais distinto de `EC` recibe HTTP 400.
