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

- **Update to the newest version:** SSH in, `sudo /opt/dk-game/update.sh`.
- **Own domain:** point an A record to the static IP, add `DOMAIN_OVERRIDE=play.example.com` to `/opt/dk-game/.env`, then `sudo /opt/dk-game/start.sh`.
- **Backups:** a database dump is written every night to `/opt/dk-game/backups` (14 days kept). Copying them to S3 comes next.
- **Logs:** `cd /opt/dk-game && sudo docker compose logs -f app`.
