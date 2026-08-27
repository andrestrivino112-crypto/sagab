FROM node:22.23.2-alpine3.24 AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .

# Vite sustituye estas variables durante el build; no son configuración de runtime.
# CI debe crear una imagen distinta por marca/cliente y nunca colocar secretos aquí.
ARG VITE_INSTITUTION_NAME=SAGAB
ARG VITE_INSTITUTION_SHORT=SAGAB
ARG VITE_APP_VERSION=production
ENV VITE_INSTITUTION_NAME=${VITE_INSTITUTION_NAME} \
    VITE_INSTITUTION_SHORT=${VITE_INSTITUTION_SHORT} \
    VITE_APP_VERSION=${VITE_APP_VERSION}

RUN npm run build

FROM nginx:1.30.4-alpine3.24

# El master de Nginx no necesita root: escucha en 8080 y usa /tmp para PID/cachés.
RUN sed -i '/^user[[:space:]]/d; s#^pid[[:space:]].*;#pid /tmp/nginx.pid;#' /etc/nginx/nginx.conf \
    && mkdir -p /tmp/nginx-client-temp /tmp/nginx-proxy-temp \
                /tmp/nginx-fastcgi-temp /tmp/nginx-uwsgi-temp /tmp/nginx-scgi-temp \
    && chown -R nginx:nginx /tmp/nginx-*-temp

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build --chown=nginx:nginx /app/dist /usr/share/nginx/html

USER nginx
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz | grep -qx healthy
