# Cómo iniciar un microservicio (ejemplo: planificacion-ms)

Esta guía explica cómo levantar **un solo microservicio** en tu máquina, con sus dependencias mínimas, sin arrancar todo el sistema.
Usamos **planificacion-ms** como ejemplo, pero los pasos sirven para cualquier servicio de `services/`.

> Para levantar todo el sistema de una vez (Windows) existe [ARRANQUE-LOCAL.md](../ARRANQUE-LOCAL.md).

---

## 1. Qué necesita planificacion-ms para arrancar

Un microservicio no funciona solo. Antes de arrancarlo necesita estas piezas:

| Pieza | Para qué | Puerto | Cómo se levanta |
|---|---|---|---|
| **PostgreSQL** (`planificacion_db`) | Guarda sus datos | 15441 | Docker, con `services/planificacion-ms/compose-dev.yml` |
| **Kafka** | Publica sus eventos (`anio.activado`, `periodo.cambiado`, `horario.publicado`) | 19092 | Docker, con `kafka/compose-dev.yml` |
| **Config server** | Entrega la configuración (`planificacion-ms-dev.yml`) | 18888 | Maven, en `infra/eduspace-config` |
| **Eureka** | Registro de servicios (el gateway y otros servicios lo consultan) | 18761 | Maven, en `infra/eduspace-eureka` |
| **auth-ms** | Emite los tokens JWT que planificacion-ms valida | 8090 | Maven, en `services/auth-ms` |

Si no necesitas login o Eureka para lo que estás probando, puedes saltarte auth-ms o Eureka, pero verás errores en las llamadas protegidas o en el registro.

**Requisitos de tu máquina:**

- Java 21 (`java -version` debe mostrar 21).
- Docker en funcionamiento (`docker ps` debe responder).
- Usar el wrapper de Maven incluido (`./mvnw`), no tener Maven instalado.

---

## 2. Orden de arranque

Hazlo en este orden. Cada paso depende del anterior:

```
1. Base de datos  →  2. Kafka  →  3. Config server  →  4. Eureka  →  5. auth-ms  →  6. planificacion-ms
```

Abre una **terminal por cada servicio Java** (config, eureka, auth-ms, planificacion-ms). Así cada log queda visible y puedes cerrarlos por separado.

---

## 3. Paso a paso

### Paso 1: base de datos de planificación

```bash
cd ~/eduspacePRACTICA/services/planificacion-ms
docker compose -f compose-dev.yml up -d
```

Verifica que el contenedor esté sano:

```bash
docker ps --filter name=eduspace-planificacion-db
```

Debe aparecer con estado `healthy` (puede tardar unos segundos).

Crea la base y el usuario `eduspace` con clave `eduspace` (el compose ya lo hace). Puerto del host: **15441**.

### Paso 2: Kafka

```bash
cd ~/eduspacePRACTICA
docker compose -f kafka/compose-dev.yml up -d
```

Kafka escucha en **localhost:19092**. Si esto no está arriba, planificacion-ms arranca igual pero falla al publicar eventos (se queda en la tabla `outbox_eventos`).

### Paso 3: config server

```bash
cd ~/eduspacePRACTICA/infra/eduspace-config
./mvnw spring-boot:run
```

Espera a ver `Started` en el log. Comprueba:

```bash
curl -s http://localhost:18888/planificacion-ms/dev | head -c 300
```

Debe devolver JSON con la configuración de planificacion-ms.

> Si el config server no está arriba, planificacion-ms **no** fallará de inmediato porque la importación es opcional (`optional:configserver:...`). Usará valores por defecto, y algunos (como el puerto 8091 o la base) pueden no coincidir. Mejor levantarlo primero.

### Paso 4: Eureka

```bash
cd ~/eduspacePRACTICA/infra/eduspace-eureka
./mvnw spring-boot:run
```

Panel: http://localhost:18761. Al arrancar planificacion-ms debe aparecer ahí como `PLANIFICACION-MS`.

### Paso 5: auth-ms (para los tokens)

```bash
cd ~/eduspacePRACTICA/services/auth-ms
./mvnw spring-boot:run
```

Comprueba que responde:

```bash
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8090/actuator/health
```

Debe devolver `200`.

### Paso 6: planificacion-ms

Antes de arrancarlo, indícale dónde está auth-ms para validar tokens. La configuración de desarrollo por defecto apunta a Keycloak (puerto 18090), que aquí no usamos. Por eso hay que sobrescribir la variable:

```bash
cd ~/eduspacePRACTICA/services/planificacion-ms
export JWK_SET_URI="http://localhost:8090/.well-known/jwks.json"
export KAFKA_BOOTSTRAP="localhost:19092"
./mvnw spring-boot:run
```

Qué significa cada variable:

- `JWK_SET_URI`: dónde obtener las claves públicas para validar el token. Sin esto, las peticiones protegidas fallan con 401.
- `KAFKA_BOOTSTRAP`: a qué broker de Kafka conectarse (por defecto ya es `localhost:19092`, la línea sirve de recordatorio).

Cuando veas `Started PlanificacionMsApplication` en el log, el servicio está listo.

---

## 4. Verificar que todo funciona

Cada comprobación te dice algo distinto. Ejecútalas en este orden:

| Qué compruebas | Comando o lugar | Resultado esperado |
|---|---|---|
| El servicio responde | `curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8091/actuator/health` | `200` |
| Está registrado en Eureka | Panel http://localhost:18761 | Aparece `PLANIFICACION-MS` |
| Las rutas de la API existen | Swagger: http://localhost:8091/swagger-ui.html | Se ven los endpoints |
| Los tópicos de Kafka existen | Kafka UI: http://localhost:18085 (si lo levantaste) | Tópicos `anio.activado`, `periodo.cambiado`, `horario.publicado` |
| Las métricas llegan | `curl -s http://localhost:8091/actuator/prometheus \| head` | Texto con métricas |

Si `/actuator/health` responde `503`, revisa el campo `components` del JSON: ahí aparece el componente que falla (casi siempre la base de datos o Kafka).

---

## 5. Problemas frecuentes

| Síntoma | Causa probable | Qué hacer |
|---|---|---|
| `Connection refused` a `localhost:15441` | La base no está levantada | Paso 1: `docker compose -f compose-dev.yml up -d` |
| `401 Unauthorized` en la API | Token inválido o `JWK_SET_URI` apunta a otro sitio | Verifica `auth-ms` (paso 5) y la variable `JWK_SET_URI` |
| El servicio no aparece en Eureka | Eureka no está levantada o la URL es otra | Paso 4; revisa `EUREKA_URL` (por defecto `http://localhost:18761/eureka`) |
| Puerto 8091 ocupado | Otro proceso usa el puerto | `lsof -i :8091` y cierra el proceso anterior |
| Los eventos no llegan a Kafka | Kafka caído o tópico no creado | Paso 2; revisa `SELECT topico, enviado_en, ultimo_error FROM outbox_eventos;` |
| Error al compilar | Versión de Java | `java -version` debe ser 21 |

---

## 6. Detener todo

Detén cada proceso con `Ctrl + C` en su terminal. Luego, si quieres apagar los contenedores:

```bash
docker compose -f ~/eduspacePRACTICA/services/planificacion-ms/compose-dev.yml down
docker compose -f ~/eduspacePRACTICA/kafka/compose-dev.yml down
```

`down` detiene los contenedores pero conserva los datos del volumen. Para borrarlos, añade `-v`, pero eso elimina la base completa.

---

## 7. Para otro servicio

Los pasos son los mismos, cambiando:

- La carpeta (`services/<nombre>-ms`).
- El `compose-dev.yml` de su base, si tiene uno.
- El puerto (`/actuator/health` y Swagger).
- Las variables de entorno que use (revisa su `*-dev.yml` en `infra/eduspace-config/config-repo/`).
