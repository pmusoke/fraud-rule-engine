# Stage 1: test and build the static frontend
FROM node:22.23.5-alpine3.24 AS build

WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY tsconfig.json vite.config.ts index.html ./
COPY public/ public/
COPY src/ src/

# Public, non-secret OIDC settings baked into the bundle (no client secret exists for this public client)
ARG VITE_KEYCLOAK_URL=http://localhost:8081
ARG VITE_KEYCLOAK_REALM=fraud-engine
ARG VITE_KEYCLOAK_CLIENT_ID=fraud-rule-admin-ui
ENV VITE_KEYCLOAK_URL=${VITE_KEYCLOAK_URL} \
    VITE_KEYCLOAK_REALM=${VITE_KEYCLOAK_REALM} \
    VITE_KEYCLOAK_CLIENT_ID=${VITE_KEYCLOAK_CLIENT_ID}

# Unit tests run as part of the image build (the Java drift checks are skipped: backend sources are not in context)
RUN npm test && npm run build

# Stage 2: serve the static files with an unprivileged nginx (runs as a non-root user, listens on 8080)
FROM nginxinc/nginx-unprivileged:1.28.2-alpine3.23

# Rendered by the image's entrypoint (envsubst) into /etc/nginx/conf.d/default.conf at container start
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html

# KEYCLOAK_URL is used in the Content-Security-Policy; API_UPSTREAM is the backend that the rule creation and fraud
# configuration endpoints are proxied to
ENV KEYCLOAK_URL=http://localhost:8081 \
    API_UPSTREAM=http://fraud-engine:8080

EXPOSE 8080
