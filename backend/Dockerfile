# Etapa 1: build reproducible con versiones parche explícitas.
# Renovate/Dependabot debe actualizar estas etiquetas y el pipeline debe escanear la imagen final.
FROM maven:3.9.16-eclipse-temurin-17-alpine AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

# Etapa 2: runtime mínimo, sin Maven/código fuente y sin privilegios de root.
FROM eclipse-temurin:17.0.20_8-jre-alpine

RUN apk add --no-cache curl \
    && addgroup -S -g 10001 sagab \
    && adduser -S -D -H -u 10001 -G sagab sagab \
    && mkdir -p /app/data/uploads \
    && chown -R 10001:10001 /app/data \
    && chmod 0750 /app/data/uploads

WORKDIR /app
COPY --from=build --chown=10001:10001 /app/target/sagab-backend-*.war app.war

USER 10001:10001
EXPOSE 8080

# Readiness comprueba conexión DB y almacenamiento en el puerto interno de gestión.
# Compose y Nginx no publican ese puerto.
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=5 \
  CMD curl --fail --silent --max-time 3 http://127.0.0.1:${SAGAB_MANAGEMENT_PORT:-9090}/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "-jar", "app.war"]
