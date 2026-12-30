# SmartLogistics — Plateforme Logistique Microservices

[![SmartLogistics CI](https://github.com/hosayni/LOGISTIC-APP/actions/workflows/ci.yml/badge.svg)](https://github.com/hosayni/LOGISTIC-APP/actions/workflows/ci.yml)

Monorepo officiel du projet **SmartLogistics** — une plateforme complète de gestion logistique basée sur une architecture **microservices** (**Java 17**, **Spring Boot 3.4.12**, **Spring Cloud 2024.0.3**) et un frontend moderne (**Angular standalone**, **Tailwind CSS**), orchestrée via **Docker Compose** avec **PostgreSQL**, **RabbitMQ**, **Kafka**, **Redis** et **MinIO / Silo (S3)**.

---

## 1. Équipe du Projet

| Membre | Nom complet | Services & Modules pris en charge |
| :--- | :--- | :--- |
| **Membre 1** | **Mohamed Hosayni** | Infrastructure (`discovery-server`, `config-server`, `api-gateway` JWT / Refresh / Redis Rate Limit), `client-service` (Clients, Adresses E.164, comptes B2B `CompanyAccount`, Utilisateurs, Flyway, Envers), DevOps (Docker Compose, CI/CD GitHub Actions) & socle Angular (`auth`, `dashboard`, `clients`, `users`). |
| **Membre 2** | **Saad Tmimi** | `shipment-service` (Expéditions, Colis, Tarification, Étiquettes PDF/ZPL, Scans idempotents, Retours RMA, Import CSV, Outbox RabbitMQ) & modules Angular `shipments` / `scan`. |
| **Membre 3** | **Meryem Ait Timchirine** | `vehicle-service` (Flotte véhicules, Capacités, Maintenance préventive, Ordres de travail) & module Angular `vehicles`. |
| **Membre 4** | **Hala El Hmaidi** | `driver-service` (Chauffeurs, Shifts HOS, Dispatch assisté & Saga, Tournées, Affectations, Preuves ePOD MinIO, Incidents) & modules Angular `drivers` / `dispatch`. |
| **Membre 5** | **Douae Zouizine** | `tracking-service` (Suivi temps réel, Kafka Streams, Alertes retard, Télémétrie GPS, Géofencing, Démo Maroc, Suivi public par jeton) & module Angular `tracking`. |
| **Membre 6** | **Ranya Daoudi** | `billing-service` (Tarifs, Paiements simulés + Outbox, Caisse COD & Reversements marchands, Factures automatiques & PDF légal, Relances, Rapports Spring Batch) & module Angular `billing`. |

---

## 2. Architecture du Monorepo

```text
LOGISTIC-APP/
├── .github/workflows/           # Pipelines CI (ci.yml) et déploiement VM (deploy.yml)
├── config-repo/                 # Configuration centralisée (.yml) chargée par Config Server
├── discovery-server/            # Eureka Discovery Server (port 8761)
├── config-server/               # Spring Cloud Config Server — profil native (port 8888)
├── api-gateway/                 # Spring Cloud Gateway + JWT + Refresh Redis + RBAC (port 8080)
├── client-service/              # Clients, Adresses E.164, B2B CompanyAccount, Utilisateurs (port 8081)
├── shipment-service/            # Expéditions, Colis, Scans, RMA, Étiquettes PDF/ZPL, Outbox (port 8082)
├── vehicle-service/             # Véhicules, Maintenance préventive, Ordres de travail (port 8083)
├── driver-service/              # Chauffeurs, Shifts HOS, Dispatch/Saga, Tournées, ePOD (port 8084)
├── tracking-service/            # Suivi temps réel, Kafka Streams, GPS, Alertes, Tracking public (port 8085)
├── billing-service/             # Tarifs, Paiements simulés + Outbox, COD, Factures, Batch (port 8086)
├── frontend-angular/            # SPA Angular standalone + Tailwind CSS (port 4200 / Nginx 80 en prod)
├── docker/                      # Scripts d'initialisation & migrations SQL PostgreSQL
├── docs/                        # Guides déploiement, QA, Swagger, tracking & workflows
├── docker-compose.yml           # Stack complète locale
├── docker-compose.dev.yml       # Infrastructure légère de développement
├── docker-compose.prod.yml      # Déploiement production
└── README.md
```

---

## 3. Cartographie des Services, Ports et Routes Gateway

| Service | Port | Nom Eureka | Routes exposées via Gateway (`:8080`) | Base de données |
| :--- | :---: | :--- | :--- | :--- |
| `discovery-server` | `8761` | — | Tableau de bord Eureka (`http://localhost:8761`) | — |
| `config-server` | `8888` | `config-server` | — | — |
| `api-gateway` | `8080` | `api-gateway` | `/api/auth/**` (login, register, refresh, logout, me) | Redis (`6379`) |
| `client-service` | `8081` | `client-service` | `/api/users/**`, `/api/clients/**`, `/api/companies/**` | `client_db` |
| `shipment-service` | `8082` | `shipment-service` | `/api/shipments/**` | `shipment_db` |
| `vehicle-service` | `8083` | `vehicle-service` | `/api/vehicles/**`, `/api/maintenance-schedules/**`, `/api/work-orders/**` | `vehicle_db` |
| `driver-service` | `8084` | `driver-service` | `/api/drivers/**`, `/api/assignments/**`, `/api/route-plans/**` | `driver_db` |
| `tracking-service` | `8085` | `tracking-service` | `/api/tracking/**` (dont liens publics `/api/tracking/public/**`) | `tracking_db` |
| `billing-service` | `8086` | `billing-service` | `/api/billing/**`, `/api/invoices/**`, `/api/reports/**` | `billing_db` |
| `frontend-angular` | `4200` / `80` | — | Reverse-proxy Nginx `/api/` → `api-gateway:8080` en prod | — |

### Infrastructure associée
- **PostgreSQL 16** : une base isolée par microservice (`client_db`, `shipment_db`, `vehicle_db`, `driver_db`, `tracking_db`, `billing_db`).
- **RabbitMQ** : messagerie asynchrone & DLQ (`notification.shipment.*`, `payment.confirmed`, facturation auto, remboursement auto sur annulation).
- **Apache Kafka** : flux télémétrie GPS & Kafka Streams pour la détection de retards (`tracking-service`).
- **Redis** : rotation des Refresh Tokens, blacklist `jti` et rate limiting sur `api-gateway`.
- **MinIO / Silo (S3)** : stockage des étiquettes PDF/ZPL et preuves de livraison ePOD.
- **Mailpit** : capture des e-mails en développement et démonstration.

---

## 4. Flux métier bout-en-bout

```mermaid
flowchart TD
    A["CLIENT : Connexion"] --> B["api-gateway + client-service (JWT, RBAC, clientId)"]
    B --> C["CLIENT : Création expédition PREPAID / COD"]
    C --> D["shipment-service -> billing-service (/internal/price)"]
    D --> E["CLIENT : Paiement frais (mode simulation)"]
    E --> F["billing-service (Payment + Outbox payment.confirmed)"]
    F --> G["RabbitMQ -> shipment-service (shippingFeeStatus=PAID, idempotent)"]
    G --> H["ADMIN : Planification & Dispatch"]
    H --> I["driver-service -> vehicle-service + shipment-service (/internal/manifest)"]
    I --> J["ADMIN : Scan RECEIVE puis LOAD (PCL-...)"]
    J --> K["shipment-service (ASSIGNED -> PICKED_UP -> IN_TRANSIT)"]
    K --> L["RabbitMQ -> tracking-service (timeline & alertes)"]
    K --> M["DRIVER : Scan DELIVERY_SCAN (?shipment= prefill)"]
    M --> N["shipment-service (OUT_FOR_DELIVERY)"]
    N --> O["DRIVER : Upload ePOD (MinIO) + Confirmation livraison"]
    O --> P["driver-service -> shipment-service (DELIVERED) + libération ressources"]
    P --> Q["RabbitMQ -> billing-service (Facture AUTO-SL-...)"]
    P --> R["PUBLIC / CLIENT / ADMIN : Suivi /track/{token} (6 événements)"]
```

---

## 5. Sécurité JWT, Redis & Contrôle d'Accès (RBAC)

- **Access Token JWT** (`HMAC-SHA256`, TTL **15 min**) avec identifiant unique **`jti`**.
- **Refresh Token** (TTL **7 jours**) stocké dans Redis avec **rotation à chaque usage** et détection de réutilisation.
- **Révocation** via blacklist Redis (`jwt:blacklist:{jti}`) lors de `/api/auth/logout`.
- **Rate Limiting** Redis : limité par IP (`X-Forwarded-For`) sur `/api/auth/**`, et par `sub` JWT sur les routes protégées.
- **Headers propagés** vers les microservices : `X-User-Id`, `X-User-Email`, `X-User-Role`, `X-Client-Id`.
- **Isolation interne** : tous les endpoints `/**/internal/**` sont bloqués à l'entrée externe par `api-gateway`.

### Comptes de démonstration (profil non-prod)

| Rôle | Email | Mot de passe |
| :--- | :--- | :--- |
| `ADMIN` | `admin@smartlogistics.com` | `admin123` |
| `CLIENT` | `client@smartlogistics.com` | `client123` |
| `DRIVER` | `driver@smartlogistics.com` | `driver123` |

### Matrice RBAC principale
- **`ADMIN`** : accès complet (dashboard, clients, entreprises B2B, utilisateurs, véhicules, chauffeurs, dispatch, scans, incidents, RMA, `reprice`, `mark-lost`, remboursements, facturation et rapports).
- **`CLIENT`** : ses profils/adresses, ses expéditions (`PREPAID`/`COD`), paiement simulé de ses frais, reçus, factures, suivi et demandes de retour RMA.
- **`DRIVER`** : ses missions assignées, scans `DELIVERY_SCAN`, preuves ePOD, encaissement COD (hors paiements déjà réglés en ligne) et suivi de tournée.
- **`PUBLIC`** : consultation du suivi via `/track/{token}` et paiement COD destinataire via lien à jeton expirant.

---

## 6. Démarrage Rapide

### Option A — Stack complète via Docker Compose
```bash
docker compose up -d --build
docker compose ps
```
Accès :
- Frontend : `http://localhost:4200`
- API Gateway : `http://localhost:8080/actuator/health`
- Eureka : `http://localhost:8761`

### Option B — Développement local (Maven + Angular)
**Prérequis** : Java 17+, Maven 3.9+, Node.js 20+, Docker & Docker Compose.

1. Lancer l'infrastructure de base :
   ```bash
   docker compose -f docker-compose.dev.yml up -d
   ```
2. Démarrer les services backend dans l'ordre :
   `discovery-server` (`8761`) → `config-server` (`8888`) → `api-gateway` (`8080`) → microservices métiers (`8081` à `8086`).
   ```bash
   cd discovery-server && mvn spring-boot:run
   ```
3. Démarrer le frontend Angular :
   ```bash
   cd frontend-angular
   npm install
   npm start
   ```
   Ouvrir `http://localhost:4200` (en production, `environment.ts` utilise `/api` via le reverse-proxy Nginx).

### Déploiement Production
Le fichier `docker-compose.prod.yml` est déployé automatiquement par `.github/workflows/deploy.yml` sur la VM Azure. Consultez la documentation dédiée :
- [Guide de déploiement](docs/DEPLOYMENT_GUIDE.md)
- [Agrégation Swagger](docs/SWAGGER_AGGREGATION.md)
- [Parcours QA acteurs](docs/QA_PARCOURS_ACTEURS.md)
- [Planification assistée](docs/PLANIFICATION_ASSISTEE.md)
- [Tournées & Scan](docs/TOURNEES_SCAN.md)

---

## 7. Tests & Vérification

```bash
# Microservices Backend
mvn -f api-gateway/pom.xml -B test
mvn -f client-service/pom.xml -B test
mvn -f shipment-service/pom.xml -B test
mvn -f vehicle-service/pom.xml -B test
mvn -f driver-service/pom.xml -B test
mvn -f tracking-service/pom.xml -B test
mvn -f billing-service/pom.xml -B test

# Frontend Angular
npm --prefix frontend-angular test -- --watch=false
npm --prefix frontend-angular run build -- --configuration=production

# Validation Docker Compose
docker compose config --quiet
docker compose -f docker-compose.prod.yml --env-file .env.prod.example config --quiet
```
