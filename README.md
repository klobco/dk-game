# DK game

An original medieval browser strategy game: grow villages, upgrade buildings, train armies, attack other players and join tribes. Free to play, in English, Slovak and Czech.

## Status

Phase 0 (foundations): accounts and login, choosing a language, joining a world, a first village with live resource production, and the building list with costs. Building upgrades, units and attacks come in phase 1.

## Run it locally

You need Java 21, Node 22 with pnpm, and PostgreSQL 16.

```bash
# database (once)
createuser -P dk          # password: dk
createdb -O dk dk
createdb -O dk dk_test

# server on http://localhost:8080
cd server && ./gradlew :app:bootRun

# client on http://localhost:3000
cd client && pnpm install && pnpm dev
```

## Run it on one server (Docker)

```bash
cd deploy
cp .env.example .env      # set DOMAIN and DB_PASSWORD
docker compose up -d --build
```

Caddy serves the game on ports 80 and 443 and gets an HTTPS certificate for `DOMAIN` automatically.

## Tests

```bash
cd server && ./gradlew test     # rules + API tests against PostgreSQL
cd client && pnpm test          # client logic and translation checks
```
