# Builds the static Nuxt client and serves it with Caddy, which also forwards /api to the game server.
FROM node:22-alpine AS build
WORKDIR /src
RUN corepack enable
COPY package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile --ignore-scripts
COPY . .
RUN pnpm nuxt prepare && pnpm build

FROM caddy:2-alpine
COPY --from=build /src/.output/public /srv
COPY Caddyfile /etc/caddy/Caddyfile
