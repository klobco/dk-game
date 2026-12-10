# Put the game online on Amazon Lightsail

Cost: one Linux server with 2 GB RAM, $12 a month. A new AWS account's Free plan credits cover it for up to 6 months.

## Once

1. **Publish the images.** Merge to `main`. The `Publish images` workflow pushes `dk-game-server` and `dk-game-web` to GitHub Container Registry (Packages on the repo page).
2. **GitHub token for the server.** GitHub → Settings → Developer settings → Personal access tokens → Tokens (classic) → Generate new token. Tick only `read:packages`. Copy the token.
3. **AWS account.** Create one at aws.amazon.com, turn on MFA for the root user, and add a budget alert (Billing → Budgets) at 15 EUR.
4. **Create the server.** Lightsail console → Create instance:
   - Region: Frankfurt (eu-central-1) or nearest to your players
   - Platform Linux, blueprint *OS only* → Ubuntu 24.04 LTS
   - Add launch script: paste all of `deploy/lightsail-setup.sh`, with `PASTE_TOKEN_HERE` replaced by the token
   - Plan: $12 (2 GB RAM, 2 vCPU, 60 GB SSD)
   - Name: `dk-game`, then Create instance
5. **Open HTTPS.** Instance → Networking → IPv4 firewall → Add rule → HTTPS (443).
6. **Static IP (recommended).** Networking → Create static IP → attach to `dk-game`, then reboot the instance so the game picks up the new address.

After 3 to 5 minutes the game runs at `https://<ip-with-dashes>.sslip.io`, for example `https://3-121-45-6.sslip.io`. To see the address: connect with SSH from the Lightsail console and run `cat /opt/dk-game/URL`.

## Later

- **Updates are automatic:** every merge to `main` publishes new images, and the server installs them within about 2 minutes (a systemd timer runs `/opt/dk-game/update.sh`). Check with `journalctl -u dk-game-update -n 20`. To update right now: `sudo /opt/dk-game/update.sh`.
- **Server created before auto update existed:** turn it on once by pasting the contents of `deploy/enable-auto-update.sh` into `sudo sh` on the server. Turn it off with `sudo systemctl disable --now dk-game-update.timer`.
- **Own domain:** point an A record to the static IP, add `DOMAIN_OVERRIDE=play.example.com` to `/opt/dk-game/.env`, then `sudo /opt/dk-game/start.sh`.
- **Backups:** a database dump is written every night to `/opt/dk-game/backups` (14 days kept). Copying them to S3 comes next.
- **Logs:** `cd /opt/dk-game && sudo docker compose logs -f app`.
