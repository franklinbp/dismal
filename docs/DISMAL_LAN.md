# Dismal en Ubuntu Server dentro de Proxmox

**Estado de la revisión inicial:** usar solo para pruebas aisladas con datos de prueba. La auditoría de dependencias de producción del panel con Next.js 14.2.35 informó una vulnerabilidad crítica y tres altas. Antes de habilitar usuarios reales, actualizar las dependencias, repetir `npm audit --omit=dev` en apps/web y verificar autenticación, permisos y migraciones.

Usar una IP privada fija o una reserva DHCP. Limitar el acceso en Proxmox a los equipos autorizados de la LAN. No publicar puertos en el router. Este perfil es independiente de Easypanel y usa Docker Compose v2, PostgreSQL 15 y Caddy con certificados internos.

## Preparación

Desde la raíz de la copia de trabajo, crear un archivo privado solo si aún no existe.

```sh
umask 077
if [ ! -e .env.lan ]; then
  (
    set -euC
    db=$(openssl rand -hex 32)
    admin=$(openssl rand -hex 32)
    aes=$(openssl rand -base64 32)
    jwt=$(openssl rand -hex 48 | openssl base64 -A)
    printf '%s\n' 'LAN_IP=' "DB_PASSWORD=$db" "ADMIN_IMPORT_DEFAULT_PASSWORD=$admin" \
      "AES_KEY=$aes" "JWT_SECRET=$jwt" 'CORS_ALLOWED_ORIGINS=' > .env.lan
  )
fi
nano .env.lan
```

Completar LAN_IP con la IPv4 privada de la VM sin puerto. El perfil calcula los orígenes permitidos. Si se restauran datos, conservar la clave AES original y las credenciales de la base existente. Guardar los secretos fuera de Git. No activar integraciones externas durante la prueba.

```sh
lan() {
  docker compose -p dismal-lan --env-file .env.lan -f docker-compose.yml -f docker-compose.lan.yml "$@"
}
lan config -q
lan up -d db
lan ps
```

El proyecto dismal-lan usa un volumen propio. V1 está vacía. Para un volumen nuevo restaurar una copia PostgreSQL compatible de Dismal con su historial Flyway antes de iniciar la API. Para actualizar una instalación existente, verificar primero el nombre del proyecto y el volumen y preparar un respaldo recuperable. V25 desactiva mercados y medios de pago de Perú. Probar las migraciones sobre una copia antes de actualizar datos reales.

```sh
lan exec -T db psql -U dismal -d dismal_db -c 'SELECT version, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5'
lan exec -T db psql -U dismal -d dismal_db -c 'SELECT count(*) FROM software'
```

Solo con el esquema confirmado y los respaldos verificados, continuar en la misma terminal.

```sh
lan up -d --build
lan ps
lan logs --tail 60 backend
lan cp gateway:/data/caddy/pki/authorities/local/root.crt ./dismal-lan.crt
openssl x509 -in dismal-lan.crt -noout -fingerprint -sha256
```

Distribuir únicamente el certificado público a los equipos administrados, comprobar su huella con el administrador y confiar en él antes de iniciar sesión. Proteger el volumen lan_certs, que contiene la clave privada de la autoridad. Si cambia LAN_IP, reconstruir la tienda y recrear la puerta de enlace.

| Servicio | Dirección con la IP de la VM |
|---|---|
| Panel | https://IP:6002/login |
| Tienda | https://IP:8081 |
| Salud de la API | https://IP:9002/actuator/health |

Verificar el inicio y cierre de sesión, el catálogo y un pedido de prueba. Los puertos HTTP del Compose base permanecen en loopback. PostgreSQL no publica un puerto. Para detener los servicios sin eliminar datos, usar `lan stop`.
