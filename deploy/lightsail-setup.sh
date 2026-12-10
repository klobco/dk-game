#!/bin/bash
# DK game: Lightsail launch script.
# Paste this whole file into "Add launch script" when creating an Ubuntu 24.04 instance on Amazon Lightsail.
# Lightsail runs launch scripts with sh, not bash, so the outer script must stay POSIX sh (the generated helper scripts use bash).
# Before pasting, replace PASTE_TOKEN_HERE with a GitHub classic token that has only the read:packages scope.
set -eu

GITHUB_USER="klobco"
GITHUB_TOKEN="PASTE_TOKEN_HERE"
APP_DIR=/opt/dk-game

export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get install -y -q docker.io docker-compose-v2 curl openssl
systemctl enable --now docker

# 1 GB swap as a safety margin, so the game server, PostgreSQL and Caddy never run the 2 GB server out of memory.
if [ ! -f /swapfile ]; then
  fallocate -l 1G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

mkdir -p "$APP_DIR/backups"
cd "$APP_DIR"

cat > docker-compose.yml <<'COMPOSE'
# Production: same services as docker-compose.yml, but using the images published by GitHub Actions.
services:
  db:
    image: postgres:16-alpine
    restart: unless-stopped
    environment:
      POSTGRES_DB: dk
      POSTGRES_USER: dk
      POSTGRES_PASSWORD: ${DB_PASSWORD:?set DB_PASSWORD in .env}
    volumes:
      - db-data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U dk -d dk"]
      interval: 5s
      timeout: 3s
      retries: 20

  app:
    image: ghcr.io/klobco/dk-game-server:${IMAGE_TAG:-latest}
    restart: unless-stopped
    depends_on:
      db:
        condition: service_healthy
    environment:
      DB_URL: jdbc:postgresql://db:5432/dk
      DB_USER: dk
      DB_PASSWORD: ${DB_PASSWORD}
      COOKIE_SECURE: ${COOKIE_SECURE:-true}
      ADMIN_EMAILS: ${ADMIN_EMAILS:-}

  web:
    image: ghcr.io/klobco/dk-game-web:${IMAGE_TAG:-latest}
    restart: unless-stopped
    depends_on:
      - app
    environment:
      DOMAIN: ${DOMAIN:-:80}
    ports:
      - "80:80"
      - "443:443"
    volumes:
      - caddy-data:/data

volumes:
  db-data:
  caddy-data:
COMPOSE

if [ ! -f .env ]; then
  cat > .env <<ENV
DB_PASSWORD=$(openssl rand -hex 24)
COOKIE_SECURE=true
DOMAIN=:80
ENV
  chmod 600 .env
fi

echo "$GITHUB_TOKEN" | docker login ghcr.io -u "$GITHUB_USER" --password-stdin

# start.sh runs at every boot. It finds the server's public IP and uses the free name <ip>.sslip.io,
# so Caddy can get an HTTPS certificate without buying a domain. Set DOMAIN_OVERRIDE in .env to use your own domain.
cat > start.sh <<'START'
#!/bin/bash
set -eu
cd /opt/dk-game
DOMAIN_OVERRIDE=$(grep -E '^DOMAIN_OVERRIDE=' .env | cut -d= -f2- || true)
if [ -n "$DOMAIN_OVERRIDE" ]; then
  DOMAIN="$DOMAIN_OVERRIDE"
else
  TOKEN=$(curl -s -m 5 -X PUT http://169.254.169.254/latest/api/token -H "X-aws-ec2-metadata-token-ttl-seconds: 60" || true)
  IP=$(curl -s -m 5 -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/public-ipv4 || true)
  if [ -z "$IP" ]; then IP=$(curl -s -m 10 https://checkip.amazonaws.com | tr -d '[:space:]'); fi
  DOMAIN="${IP//./-}.sslip.io"
fi
sed -i "s/^DOMAIN=.*/DOMAIN=$DOMAIN/" .env
docker compose pull -q
docker compose up -d
echo "https://$DOMAIN" > URL
echo "DK game is running at https://$DOMAIN"
START

# update.sh pulls the newest images published from the main branch and restarts what changed.
cat > update.sh <<'UPDATE'
#!/bin/bash
set -eu
cd /opt/dk-game
docker compose pull -q
docker compose up -d
docker image prune -f > /dev/null
UPDATE

# backup.sh dumps the database every night and keeps 14 days.
cat > backup.sh <<'BACKUP'
#!/bin/bash
set -eu
cd /opt/dk-game
docker compose exec -T db pg_dump -U dk dk | gzip > "backups/dk-$(date +%F).sql.gz"
find backups -name 'dk-*.sql.gz' -mtime +14 -delete
BACKUP

chmod +x start.sh update.sh backup.sh
echo "15 3 * * * root /opt/dk-game/backup.sh" > /etc/cron.d/dk-game-backup

cat > /etc/systemd/system/dk-game.service <<'UNIT'
[Unit]
Description=DK game
Requires=docker.service
After=docker.service network-online.target
Wants=network-online.target

[Service]
Type=oneshot
RemainAfterExit=yes
ExecStart=/opt/dk-game/start.sh

[Install]
WantedBy=multi-user.target
UNIT

# Auto update: every 2 minutes install whatever main has published (same as deploy/enable-auto-update.sh).
cat > /etc/systemd/system/dk-game-update.service <<'UNIT'
[Unit]
Description=DK game: install new images from GitHub
Requires=docker.service
After=docker.service dk-game.service

[Service]
Type=oneshot
ExecStart=/opt/dk-game/update.sh
UNIT

cat > /etc/systemd/system/dk-game-update.timer <<'UNIT'
[Unit]
Description=DK game: check for new images every 2 minutes

[Timer]
OnBootSec=3min
OnUnitActiveSec=2min

[Install]
WantedBy=timers.target
UNIT

systemctl daemon-reload
systemctl enable dk-game.service
systemctl start dk-game.service
systemctl enable --now dk-game-update.timer
