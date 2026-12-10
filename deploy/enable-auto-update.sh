#!/bin/sh
# Makes the server install every new version published from main by itself.
# A systemd timer runs /opt/dk-game/update.sh every 2 minutes; it pulls the newest images and
# restarts only containers whose image changed, so when nothing is new it does nothing.
# Safe to run more than once. Run as root: sudo sh enable-auto-update.sh
set -eu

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
systemctl enable --now dk-game-update.timer
echo "Auto update is on. See runs with: journalctl -u dk-game-update -n 20"
