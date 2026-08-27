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
COPY --from=build --chown=10001:10001 /app/target/sagab-backend-*.jar app.jar

USER 10001:10001
EXPOSE 8080

# Un 401 en /api/auth/me confirma que Tomcat y la cadena de seguridad pública responden. Actuator
# escucha en el puerto interno de gestión y no se publica desde esta imagen/Compose.
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=5 \
  CMD sh -c '[ "$(curl --silent --output /dev/null --write-out "%{http_code}" --max-time 3 http://127.0.0.1:8080/api/auth/me)" = "401" ]'

ENTRYPOINT ["java", "-jar", "app.jar"]
