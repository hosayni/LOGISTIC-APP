# Rapport Final QA & Préparation Mise en Production (`qa/RAPPORT_FINAL.md`)

Date : 2026-12-29  
Branche : `main` (commits locaux `3b335c6`, `c8a6d25`, `cf23555`, `9721a90` — **aucun `git push`, aucune publication Docker Hub, aucun déploiement exécuté**).

---

## 1. Décisions projet appliquées
1. **HTTP uniquement sur adresse IP (pas de nom de domaine / HTTPS)** : aucune config TLS ajoutée (`P0-12` ignoré). Risques et replis navigateur documentés dans [DEPLOYMENT_GUIDE.md](../docs/DEPLOYMENT_GUIDE.md).
2. **Paiement en ligne simulé actif en production** : `PaymentProvider` + `MockPaymentProvider` activés via `PAYMENT_SIMULATION_ENABLED=true`, aucun argent réel, aucun champ de carte bancaire, ancien webhook sandbox désactivé/masqué en prod.

---

## 2. Résultats globaux des tests exécutés

### Backend (Maven — 9 / 9 `BUILD SUCCESS`, **264 / 264 tests PASS**)
| Microservice | Tests | Échecs | Erreurs | Statut |
|---|---|---|---|---|
| `config-server` | 0 | 0 | 0 | `PASS` (build) |
| `discovery-server` | 0 | 0 | 0 | `PASS` (build) |
| `api-gateway` | 26 | 0 | 0 | `PASS` |
| `client-service` | 57 | 0 | 0 | `PASS` |
| `shipment-service` | 47 | 0 | 0 | `PASS` |
| `vehicle-service` | 26 | 0 | 0 | `PASS` |
| `driver-service` | 51 | 0 | 0 | `PASS` |
| `tracking-service` | 24 | 0 | 0 | `PASS` |
| `billing-service` | 33 | 0 | 0 | `PASS` |
| **Total backend** | **264** | **0** | **0** | **`PASS`** |

### Frontend Angular & Infrastructure
- **Build production Angular (`ng build --configuration=production`)** : `PASS` (0 erreur ; avertissement CommonJS connu pour `leaflet`).
- **Tests unitaires Vitest (`npm test -- --watch=false`)** : `PASS` (**8 / 8 fichiers, 17 / 17 tests**).
- **Validation Docker Compose (`docker-compose.yml` + `docker-compose.prod.yml`)** : `PASS` (`COMPOSE_VALID`).
- **Exécution live multi-conteneurs en local** : **`BLOCKED`** (`failed to connect to the docker API at unix:///var/run/docker.sock: connect: no such file or directory`).

### Synthèse des rapports QA (`qa/`)
| Rapport | PASS | FAIL | BLOCKED |
|---|---|---|---|
| [01_smoke.md](01_smoke.md) | Builds 9/9 + Angular + Compose | 0 | Démarrage Docker local |
| [02_admin.md](02_admin.md) | 12 | 0 | 1 (E2E live) |
| [03_client.md](03_client.md) | 10 | 0 | 1 (E2E live) |
| [04_driver.md](04_driver.md) | 10 | 0 | 1 (mobile réel HTTP) |
| [05_e2e.md](05_e2e.md) | 6 | 0 | 1 (E2E live) |
| [06_security.md](06_security.md) | 17 | 0 | 1 (scan live) |
| [07_integration.md](07_integration.md) | 15 | 0 | 1 (brokers live) |

---

## 3. Bugs P0 / P1 / P2 corrigés (Phases 2 à 4)
- **B1 (P0 Sécurité)** : `CodController.handover` vérifie désormais l'identité réelle du chauffeur (`DRIVER:<ownId> → DEPOT_SAFE`) via `GET /api/drivers/internal/by-user/{userId}` (endpoint bloqué en externe par la Gateway).
- **B2 (P1)** : remise à zéro quotidienne du temps de conduite HOS sur `Africa/Casablanca` via `DriverShiftService.computeTodayDrivingMinutes`.
- **B3 (P1)** : `POST /api/shipments/internal/{id}/release-assignment` remet une expédition annulée à `CREATED` si aucun colis n'a été scanné (sinon `AT_HUB`) et nettoie les champs de tournée.
- **B4 (P1)** : bouton ADMIN « Annuler la mission » ajouté avec `ConfirmDialogService`.
- **B5 (P2 UI)** : contraste `text-white` corrigé sur la carte « Mes missions » du tableau de bord chauffeur.
- **B6 (P0 Sécurité)** : `ClientController` contrôle la propriété via `X-User-Id`/`X-Client-Id` et verrouille `email` et `companyId` sur `PUT /api/clients/{id}` pour le rôle `CLIENT`.
- **B8 (P1)** : anciens boutons/blocs sandbox webhook masqués en production (`!environment.production`) dans `invoice-panel` et `reports-panel`.
- **B9 (P1 Sécurité)** : `RoutePlanController.getPlan` interdit à un chauffeur de lire la tournée d'un autre (`403`).
- **B10 (P1 Facturation)** : `ShipmentDeliveredBillingListener` traite désormais `shippingPrice` comme **HT** et pré-calcule `vatAmount20` (+20 %), `vatAmount` et `totalTtc` dès la création du brouillon `PENDING`, garantissant zéro saut de montant lors de `InvoiceIssuanceService.issue()`.
- **P0-7** : sélection d'un compte `userId` obligatoire lors de la création d'un chauffeur.
- **P0-9** : `SellerFiscalConfigValidator` (`@Profile("prod")`) échoue au démarrage si `BILLING_SELLER_ICE` ≠ 15 chiffres ou IF/RC manquant ; valeurs factices retirées du profil `prod`.
- **P0-10** : `ProdAdminBootstrap` (`@Profile("prod")`) dans `client-service`, `SPRING_PROFILES_ACTIVE=prod` sur les services, `TRACKING_DEMO_ENABLED=false` et `PAYMENT_SIMULATION_ENABLED=true` dans `docker-compose.prod.yml`.
- **Paiement simulé complet** : `Payment` + `MockPaymentProvider` + `ShipmentInfoClient` + intégration `ONLINE_SIMULATION → BANK` pour les reversements COD + événement `payment.confirmed` vers `shipment-service` + blocage `PREPAID` non payé au dispatch + badge chauffeur « Déjà payé en ligne — ne rien encaisser » + page `/pay/:token` et `/billing/pay/:id`.
- **UI/UX & HTTP sans domaine** : suppression du jargon technique, sélecteurs réels dans `cod-panel`, `nginx.conf` (`server_name _`, `client_max_body_size 15m`), pré-remplissage scan + bannière HTTP, ePOD `capture="environment"`, repli téléchargement `.zpl`, page client `/profile`, distinction « Tournées & Affectations » / « Gestion des chauffeurs ».

---

## 4. Points restants (séparés clairement)

### Améliorations techniques / fonctionnalités manquantes (hors bugs bloquants)
- Queues/topics orphelins à brancher ultérieurement : `billing.shipment.review.v1` (DLQ), `vehicle.compliance.blocked.v1`, `tracking.geofence.entered.v1`, `tracking.geofence.exited.v1`.
- Authentification inter-services (mTLS ou clé partagée) sur le réseau Docker interne pour les routes `/internal/**`.
- Passage futur en HTTPS (Caddy + Let's Encrypt) dès acquisition d'un nom de domaine.

### Vérifications `BLOCKED` à exécuter sur un environnement avec Docker
- Démarrage complet de `docker-compose.prod.yml` avec `.env.prod` réel (PostgreSQL, Flyway, `ProdAdminBootstrap`, RabbitMQ, Kafka, Redis, MinIO, Eureka, Gateway, Frontend).
- Migration SQL `docker/postgres/workflow-upgrade.sql` sur une base existante (ajout `shipments.payment_status`).
- Smoke test navigateur sur `http://<IP_VM>` : login, paiement simulé `PREPAID` & lien public `COD`, upload ePOD mobile `capture="environment"`, téléchargement PDF/ZPL.

---

## 5. Verdict
**GO CONDITIONNEL** : le code, la sécurité applicative, le paiement simulé, la cohérence HT/TVA **B10** et la compatibilité HTTP sont prêts et **100 % verts** en tests automatisés (**264/264 backend, 17/17 frontend, build prod Angular OK, Compose OK**). Le passage en production définitive dépend de :
1. La publication des **10 nouvelles images Docker Hub (`:latest`)** (déclenchée automatiquement par le push sur `main` via `.github/workflows/docker-publish.yml`).
2. L'exécution du smoke test live sur la VM après déploiement (la migration `payment_status` est désormais intégrée dans `.github/workflows/deploy.yml` ; vérifier que `BILLING_SELLER_*`, `BOOTSTRAP_ADMIN_*` et `PAYMENT_SIMULATION_ENABLED=true` sont bien renseignés dans `/opt/smartlogistics/.env.prod`).

---

## 6. Procédure de publication Docker Hub & déploiement (NE PAS exécuter sans accord)

1. **Pousser les commits locaux** (quand validé) :
   ```bash
   git push origin main
   ```
2. **Construire et publier les 10 images `:latest` sur Docker Hub** :
   - Automatique via GitHub Actions (`.github/workflows/docker-publish.yml`) après push sur `main`, **ou** manuellement :
   ```bash
   docker login
   export DOCKERHUB_USERNAME=<votre_compte>
   for svc in config-server discovery-server api-gateway client-service shipment-service vehicle-service driver-service tracking-service billing-service frontend-angular; do
     docker build -t "$DOCKERHUB_USERNAME/smartlogistics-$svc:latest" "./$svc"
     docker push "$DOCKERHUB_USERNAME/smartlogistics-$svc:latest"
   done
   ```
3. **Mettre à jour la VM de production** :
   ```bash
   cd /opt/smartlogistics
   git fetch origin main && git reset --hard origin/main
   # Renseigner dans .env.prod : BILLING_SELLER_ICE, BILLING_SELLER_IF, BILLING_SELLER_RC,
   # BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD, PAYMENT_SIMULATION_ENABLED=true
   docker compose -f docker-compose.prod.yml --env-file .env.prod pull
   docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --remove-orphans
   ```
   *(Sur base PostgreSQL existante, appliquer `docker/postgres/workflow-upgrade.sql` pour ajouter `shipments.payment_status`.)*
