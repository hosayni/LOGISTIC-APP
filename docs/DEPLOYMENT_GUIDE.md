# Guide de Déploiement Production — SmartLogistics (Azure VM / VPS Ubuntu)

Ce guide explique en **5 étapes** comment déployer les 10 images Docker Hub pré-construites via [docker-compose.prod.yml](../docker-compose.prod.yml) et activer le déploiement continu ([deploy.yml](../.github/workflows/deploy.yml)) sur une VM **Azure for Students** (`Standard_B2as_v2` 8 Go RAM recommandée ou `Standard_B2ls_v2` 4 Go RAM) ou tout VPS Ubuntu.

---

## Étape 1 — Créer la VM Ubuntu (Azure for Students)
1. Dans le portail Azure (**Virtual Machines → Create**), choisissez :
   - **Image** : Ubuntu Server 24.04 LTS
   - **Taille** : `Standard_B2as_v2` (2 vCPU, 8 Go RAM — idéal pour les 6 microservices + Kafka) ou `Standard_B2ls_v2` (2 vCPU, 4 Go RAM + swap 4 Go)
   - **Authentification** : clé SSH (générez une paire dédiée pour le déploiement : `ssh-keygen -t ed25519 -f ~/.ssh/smartlogistics_deploy -N ""`)
2. Dans l'onglet **Networking (NSG)**, autorisez uniquement les ports entrants :
   - `22` (SSH)
   - `80` (HTTP — redirection Let's Encrypt)
   - `443` (HTTPS)
   *(Les bases de données, Kafka, RabbitMQ, Redis, MinIO et ports `8080`–`8086` restent liés à `127.0.0.1`.)*

---

## Étape 2 — Installer Docker & préparer `/opt/smartlogistics`
Connectez-vous en SSH à la VM puis exécutez :

```bash
curl -fsSL https://get.docker.com | sh
sudo usermod -aG docker "$USER"
newgrp docker

# Swap 4 Go recommandé sur une VM 4 Go RAM
sudo fallocate -l 4G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

# Cloner le dépôt et configurer les secrets (jamais commités)
sudo mkdir -p /opt/smartlogistics && sudo chown "$USER:$USER" /opt/smartlogistics
git clone https://github.com/hosayni/LOGISTIC-APP.git /opt/smartlogistics
cd /opt/smartlogistics
cp .env.prod.example .env.prod
nano .env.prod   # Renseigner DOCKERHUB_USERNAME, POSTGRES_PASSWORD, JWT_SECRET, MINIO_ROOT_PASSWORD, HMAC_WEBHOOK_SECRET, DOMAIN_NAME
```

*(Note : créez également `tracking_db` lors du premier démarrage PostgreSQL si `init-dbs.sql` ne l'inclut pas encore : `docker exec smartlogistics-postgres psql -U smartlogistics -d postgres -c "CREATE DATABASE tracking_db;"`.)*

---

## Étape 3 — Configurer un domaine gratuit (GitHub Student Developer Pack)
1. Activez un domaine gratuit via le **GitHub Student Developer Pack** (ex. **Namecheap `.me`** ou **Name.com `.dev`**).
2. Dans les réglages DNS du registrar, ajoutez un enregistrement **`A`** :
   - **Host** : `@` (et `www` si souhaité)
   - **Value** : `<IP_PUBLIQUE_DE_LA_VM_AZURE>`
   - **TTL** : automatique ou `300`

---

## Étape 4 — Reverse Proxy HTTPS gratuit (Caddy recommandé)
**Caddy** gère automatiquement les certificats TLS **Let's Encrypt** et leur renouvellement :

```bash
sudo apt install -y debian-keyring debian-archive-keyring apt-transport-https curl
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | sudo gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' | sudo tee /etc/apt/sources.list.d/caddy-stable.list
sudo apt update && sudo apt install -y caddy
```

Remplacez `/etc/caddy/Caddyfile` (adaptez `smartlogistics.me` à votre `DOMAIN_NAME`) :

```caddyfile
smartlogistics.me {
    handle /api/* {
        reverse_proxy localhost:8080
    }
    handle {
        reverse_proxy localhost:4200
    }
}
```

Puis rechargez Caddy : `sudo systemctl reload caddy`.

*(Alternative : **Nginx + Certbot** avec `proxy_pass http://127.0.0.1:8080` pour `/api/` et `proxy_pass http://127.0.0.1:4200` pour `/`, puis `sudo certbot --nginx -d smartlogistics.me`.)*

---

## Étape 5 — Connecter GitHub Actions (CD automatique)
Dans **GitHub → Settings → Secrets and variables → Actions** :
1. Ajoutez les **Secrets** :
   - `VM_HOST` : IP publique de la VM Azure (ou votre domaine)
   - `VM_USER` : utilisateur SSH (ex. `azureuser`)
   - `VM_SSH_KEY` : contenu de la clé privée `~/.ssh/smartlogistics_deploy`
   - `VM_PORT` *(optionnel, défaut `22`)*
2. Ajoutez la **Variable** de dépôt :
   - `ENABLE_AUTO_DEPLOY` = `true` (déclenche automatiquement le déploiement après chaque succès de `Docker Publish` sur `main`).
3. Vous pouvez aussi lancer un déploiement à la demande depuis **Actions → Deploy to Production VM → Run workflow**.

---

## Mode d'exploitation actuel : HTTP sur adresse IP (sans nom de domaine)

> **Décision projet :** la production tourne actuellement en **HTTP (`http://<IP_PUBLIQUE>`)** sans nom de domaine ni TLS/HTTPS.

### Risques connus & acceptés temporairement
- **Transit non chiffré :** les identifiants de connexion, jetons JWT, liens publics de suivi/paiement et données clients (emails, téléphones, adresses) circulent en clair entre le navigateur et la VM.
- **API navigateur bloquées hors contexte sécurisé (`https://` ou `localhost`) :**
  - Caméra temps réel (`navigator.mediaDevices.getUserMedia`) bloquée → utiliser le mode saisie manuelle / douchette USB pour le scan et `<input type="file" capture="environment">` pour la photo ePOD.
  - Géolocalisation GPS navigateur (`navigator.geolocation`) bloquée.
  - Presse-papiers (`navigator.clipboard.writeText`) bloqué → repli automatique en téléchargement de fichier `.zpl`.
- **Recommandation future :** dès l'obtention d'un nom de domaine, activer Caddy + Let's Encrypt (Étapes 3 et 4 ci-dessus).

---

## Mise à jour des images Docker Hub (`latest`)

`docker-compose.prod.yml` consomme les images pré-construites `${DOCKERHUB_USERNAME}/smartlogistics-<service>:latest`. Tant que de nouvelles images ne sont pas construites et publiées sur Docker Hub, la VM continue d'exécuter l'ancien code.

1. **Via GitHub Actions (recommandé) :** après validation et push sur `main`, le workflow `.github/workflows/docker-publish.yml` construit et pousse les 10 images vers Docker Hub (ou déclenchement manuel via `workflow_dispatch`).
2. **Manuellement (si besoin) :**
   ```bash
   docker login
   export DOCKERHUB_USERNAME=<votre_compte>
   for svc in config-server discovery-server api-gateway client-service shipment-service vehicle-service driver-service tracking-service billing-service frontend-angular; do
     docker build -t "$DOCKERHUB_USERNAME/smartlogistics-$svc:latest" "./$svc"
     docker push "$DOCKERHUB_USERNAME/smartlogistics-$svc:latest"
   done
   ```
3. **Sur la VM de production (après publication des images) :**
   ```bash
   cd /opt/smartlogistics
   git fetch origin main && git reset --hard origin/main
   # Renseigner BOOTSTRAP_ADMIN_*, BILLING_SELLER_*, PAYMENT_SIMULATION_ENABLED dans .env.prod
   docker compose -f docker-compose.prod.yml --env-file .env.prod pull
   docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --remove-orphans
   ```

