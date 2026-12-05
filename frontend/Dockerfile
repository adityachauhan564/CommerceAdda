# syntax=docker/dockerfile:1.7

FROM node:22-alpine AS builder
WORKDIR /app

ARG VITE_API_BASE_URL=""
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}

RUN corepack enable && corepack prepare pnpm@10.33.2 --activate

COPY package.json pnpm-workspace.yaml pnpm-lock.yaml ./
COPY frontend/package.json ./frontend/
RUN pnpm install --frozen-lockfile --filter commerceadda-frontend...

COPY frontend ./frontend
RUN pnpm build:web

FROM nginx:1.27-alpine AS runtime
RUN addgroup -S commerceadda && adduser -S commerceadda -G commerceadda \
    && mkdir -p /var/cache/nginx /var/log/nginx /var/run \
    && chown -R commerceadda:commerceadda /var/cache/nginx /var/log/nginx /var/run /usr/share/nginx/html

COPY frontend/nginx.conf /etc/nginx/nginx.conf
COPY --from=builder --chown=commerceadda:commerceadda /app/frontend/dist /usr/share/nginx/html

USER commerceadda
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1

CMD ["nginx", "-g", "daemon off;"]
