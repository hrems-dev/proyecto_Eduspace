# Comandos por servicio (DEV)

Cada servicio se levanta en su propia terminal. El orden es: infraestructura, luego config, eureka y gateway, luego cada servicio.

---

## Infraestructura compartida

### Kafka, Kafka UI, MinIO y Mailpit

```bash
cd ~/eduspacePRACTICA
docker compose -f kafka/compose-dev.yml up -d
```

### Config Server (:18888)

```bash
cd ~/eduspacePRACTICA/infra/eduspace-config
./mvnw spring-boot:run
```

### Eureka (:18761)

```bash
cd ~/eduspacePRACTICA/infra/eduspace-eureka
./mvnw spring-boot:run
```

### Gateway (:18080)

```bash
cd ~/eduspacePRACTICA/infra/eduspace-gateway
./mvnw spring-boot:run
```

### Keycloak (:18090), emisor de tokens por defecto

```bash
cd ~/eduspacePRACTICA
infra/keycloak/levantar-dev.sh
```

---

## auth-ms (:8090, base :15440)

### Base de datos

```bash
cd ~/eduspacePRACTICA/services/auth-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/auth-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/auth-ms
./mvnw spring-boot:run
```

### Verificar

```bash
curl -s localhost:8090/.well-known/jwks.json
```

---

## planificacion-ms (:8091, base :15441)

### Base de datos

```bash
cd ~/eduspacePRACTICA/services/planificacion-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/planificacion-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/planificacion-ms
./mvnw spring-boot:run
```

### Verificar

```bash
curl -s localhost:8091/actuator/health
```

---

## alumnos-ms (:8092, base :15442)

### Base de datos

```bash
cd ~/eduspacePRACTICA/services/alumnos-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/alumnos-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/alumnos-ms
./mvnw spring-boot:run
```

### Verificar

```bash
curl -s localhost:8092/actuator/health
```

---

## matricula-ms (:8093, base :15443)

### Base de datos

```bash
cd ~/eduspacePRACTICA/services/matricula-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/matricula-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/matricula-ms
./mvnw spring-boot:run
```

### Verificar

```bash
curl -s localhost:8093/actuator/health
```

---

## asistencia-ms (:8094, base :15444)

### Base de datos

```bash
cd ~/eduspacePRACTICA/services/asistencia-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/asistencia-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/asistencia-ms
./mvnw spring-boot:run
```

### Verificar

```bash
curl -s localhost:8094/actuator/health
```

---

## calificaciones-ms (:8095, base :15445)

### Base de datos

```bash
cd ~/eduspacePRACTICA/services/calificaciones-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/calificaciones-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/calificaciones-ms
./mvnw spring-boot:run
```

### Verificar

```bash
curl -s localhost:8095/actuator/health
```

---

## pago-ms (:8096, base :15446)

### Base de datos

```bash
cd ~/eduspacePRACTICA/services/pago-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/pago-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/pago-ms
./mvnw spring-boot:run
```

### Verificar

```bash
curl -s localhost:8096/actuator/health
```

---

## examenes-ms (:8097, base :15447)

### Base de datos

```bash
cd ~/eduspacePRACTICA/services/examenes-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/examenes-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/examenes-ms
./mvnw spring-boot:run
```

### Verificar

```bash
curl -s localhost:8097/actuator/health
```

---

## tareas-ms (:8098, base :15448)

### Base de datos

```bash
cd ~/eduspacePRACTICA/services/tareas-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/tareas-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/tareas-ms
./mvnw spring-boot:run
```

### Verificar

```bash
curl -s localhost:8098/actuator/health
```

---

## notificaciones-ms (:8099, base :15449, Mailpit :18025)

### Base de datos y Mailpit

```bash
cd ~/eduspacePRACTICA/services/notificaciones-ms
docker compose -f compose-dev.yml up -d
```

### Variables de entorno

```bash
cd ~/eduspacePRACTICA/services/notificaciones-ms
cp .env.example .env
```

### Ejecutar

```bash
cd ~/eduspacePRACTICA/services/notificaciones-ms
./mvnw spring-boot:run
```

### Ejecutar sin Config Server ni Eureka (aislado)

```bash
cd ~/eduspacePRACTICA/services/notificaciones-ms
./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.config.name=application,notificaciones-ms --spring.config.additional-location=file:../../infra/eduspace-config/config-repo/ --spring.cloud.config.enabled=false --eureka.client.enabled=false --app.clients.alumnos.url=http://localhost:8092"
```

### Verificar

```bash
curl -s localhost:8099/actuator/health
```

---

## Verificación general

```bash
curl -s localhost:18761/eureka/apps | grep -o '<name>[^<]*' | sort -u
```

## Apagar un servicio

```bash
cd ~/eduspacePRACTICA/services/<servicio>
docker compose -f compose-dev.yml down
```

## Recrear la base de un servicio desde cero

```bash
cd ~/eduspacePRACTICA/services/<servicio>
docker compose -f compose-dev.yml down -v
docker compose -f compose-dev.yml up -d
```
