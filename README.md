# SmartLogistics — Plateforme Logistique Microservices

[![SmartLogistics CI](https://github.com/hosayni/LOGISTIC-APP/actions/workflows/ci.yml/badge.svg)](https://github.com/hosayni/LOGISTIC-APP/actions/workflows/ci.yml)

Monorepo officiel du projet **SmartLogistics** (Java 17 / Spring Boot 3.4 / Spring Cloud 2024.0 + Angular standalone / Tailwind CSS).

Ce socle a été préparé par le **Membre 1** afin que les 5 autres développeurs puissent cloner le dépôt, créer leur branche `feature/<service>` et intégrer leurs microservices et modules Angular sans conflit de ports, de routage ou de sécurité.

---

## 1. Architecture du Monorepo

```text
smartlogistics/
├── config-repo/                 # Configuration centralisée (.yml) chargée par Config Server
├── discovery-server/            # Eureka Discovery Server (port 8761)
├── config-server/               # Spring Cloud Config Server - profil native (port 8888)
├── api-gateway/                 # Spring Cloud Gateway + Auth JWT + RBAC (port 8080)
├── client-service/              # Microservice métier Clients + Adresses (port 8081)
├── frontend-angular/            # SPA Angular standalone + Tailwind CSS (port 4200)
├── docker-compose.dev.yml       # PostgreSQL client_db (5432) + réseau smartlogistics-net
└── README.md
```

---

## 2. Cartographie des Services, Ports et Routes Gateway

| Service | Membre | Port | Nom Eureka | Routes exposées via Gateway (`:8080`) | Base PostgreSQL |
| :--- | :--- | :---: | :--- | :--- | :--- |
| `discovery-server` | Membre 1 | `8761` | — | Tableau de bord Eureka (`http://localhost:8761`) | — |
| `config-server` | Membre 1 | `8888` | `config-server` | — | — |
| `api-gateway` | Membre 1 | `8080` | `api-gateway` | `/api/auth/register`, `/api/auth/login`, `/api/auth/me` | — |
| `client-service` | Membre 1 | `8081` | `client-service` | `/api/clients/**` | `client_db` (`5432`) |
| `shipment-service` | Membre 2 | `8082` | `shipment-service` | `/api/shipments/**` | `shipment_db` (`5433`) |
| `vehicle-service` | Membre 3 | `8083` | `vehicle-service` | `/api/vehicles/**` | `vehicle_db` (`5434`) |
| `driver-service` | Membre 4 | `8084` | `driver-service` | `/api/drivers/**`, `/api/assignments/**` | `driver_db` (`5435`) |
| `tracking-service` | Membre 5 | `8085` | `tracking-service` | `/api/tracking/**` | `tracking_db` (`5436`) |
| `billing-service` | Membre 6 | `8086` | `billing-service` | `/api/billing/**`, `/api/invoices/**`, `/api/reports/**` | `billing_db` (`5437`) |
| `frontend-angular` | Tous | `4200` | — | Appelle uniquement `http://localhost:8080/api` | — |

---

## 3. Ordre de Lancement en Local

### Prérequis
- Java 17+, Maven 3.9+
- Node.js 20+ & npm
- Docker & Docker Compose

### Étape 1 — Base de données PostgreSQL
```bash
docker compose -f docker-compose.dev.yml up -d
```

### Étape 2 — Services Backend (dans l'ordre exact)
Ouvrez un terminal par service à la racine du monorepo :

1. **Discovery Server (port 8761)** :
   ```bash
   cd discovery-server && mvn spring-boot:run
   ```
   Vérifier : `http://localhost:8761` et `http://localhost:8761/actuator/health`

2. **Config Server (port 8888)** :
   ```bash
   cd config-server && mvn spring-boot:run
   ```
   Vérifier : `http://localhost:8888/actuator/health` et `http://localhost:8888/client-service/default`

3. **API Gateway (port 8080)** :
   ```bash
   cd api-gateway && mvn spring-boot:run
   ```
   Vérifier : `http://localhost:8080/actuator/health`

4. **Client Service (port 8081)** :
   ```bash
   cd client-service && mvn spring-boot:run
   ```
   - Santé : `http://localhost:8081/actuator/health`
   - Swagger UI : `http://localhost:8081/swagger-ui.html`

### Étape 3 — Frontend Angular (port 4200)
```bash
cd frontend-angular
npm install
npm start
```
Ouvrir `http://localhost:4200`.

---

## 4. Sécurité JWT & Contrôle d'Accès (RBAC)

La Gateway (`api-gateway`) gère l'authentification JWT (HMAC-SHA256 via JJWT) et propage vers les microservices les en-têtes HTTP validés :
- `X-User-Email`
- `X-User-Role` (`ADMIN`, `CLIENT`, `DRIVER`)

### Comptes de démonstration pré-chargés dans `api-gateway`

| Rôle | Email | Mot de passe |
| :--- | :--- | :--- |
| `ADMIN` | `admin@smartlogistics.com` | `admin123` |
| `CLIENT` | `client@smartlogistics.com` | `client123` |
| `DRIVER` | `driver@smartlogistics.com` | `driver123` |

### Matrice RBAC pré-configurée sur la Gateway
- `ADMIN` : accès complet à toutes les routes `/api/**` (y compris `DELETE /api/clients/**`).
- `CLIENT` : `/api/clients/**` (sauf `DELETE`), `/api/shipments/**`, `/api/tracking/**`, `/api/billing/**`, `/api/invoices/**`, `/api/reports/**`.
- `DRIVER` : `/api/shipments/**`, `/api/vehicles/**`, `/api/drivers/**`, `/api/assignments/**`, `/api/tracking/**`.

---

## 5. Guide pour les Membres 2 à 6

### A. Convention Git
Créez toujours une branche dédiée depuis `main` à jour :
```bash
git checkout main
git pull origin main
git checkout -b feature/<nom-du-service>
# Exemples : feature/shipment-service, feature/vehicle-service, feature/driver-service
```

### B. Ajouter votre microservice Spring Boot
1. Créez le dossier `<nom-du-service>/` à la racine du monorepo (en suivant le modèle de `client-service/`).
2. Ajoutez les dépendances essentielles dans votre `pom.xml` :
   - `spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`
   - `spring-cloud-starter-netflix-eureka-client`
   - `spring-cloud-starter-config`
   - `org.postgresql:postgresql`
   - `org.springdoc:springdoc-openapi-starter-webmvc-ui`
3. Dans `<nom-du-service>/src/main/resources/application.yml` :
   ```yaml
   spring:
     application:
       name: shipment-service # Remplacer par le nom Eureka du tableau section 2
     config:
       import: optional:configserver:${CONFIG_SERVER_URI:http://localhost:8888}
   ```
4. Complétez votre fichier YAML centralisé déjà prêt dans `config-repo/<nom-du-service>.yml` (le port est déjà réservé !).
5. **Ne recréez pas** la validation JWT dans votre microservice : lisez directement les headers propagés par la Gateway :
   ```java
   @RequestHeader(value = "X-User-Email", required = false) String userEmail,
   @RequestHeader(value = "X-User-Role", required = false) String userRole
   ```
6. La route dans `api-gateway` (`config-repo/api-gateway.yml`) est **déjà configurée** vers `lb://<nom-du-service>`.

### C. Ajouter votre base PostgreSQL dans `docker-compose.dev.yml`
Décommentez ou ajoutez votre bloc `postgres-<domaine>` en utilisant le port hôte réservé (`5433` à `5437`) sur le réseau `smartlogistics-net`.

### D. Ajouter vos écrans Angular
1. Codez uniquement dans votre dossier déjà câblé et lazy-loaded :
   `frontend-angular/src/app/features/<domaine>/` (`shipments`, `vehicles`, `drivers`, `tracking` ou `billing`).
2. Remplacez le composant placeholder par vos composants standalone et routes enfants dans `<domaine>.routes.ts`.
3. Appelez toujours `${environment.apiUrl}/<votre-prefixe>` (ex. `http://localhost:8080/api/shipments`) : le `jwtInterceptor` ajoute automatiquement le token `Bearer`.

---

## 6. Vérification et Tests

```bash
# Infrastructure & Client Service
mvn -f discovery-server/pom.xml clean test-compile
mvn -f config-server/pom.xml clean test-compile
mvn -f api-gateway/pom.xml clean test
mvn -f client-service/pom.xml clean test

# Frontend Angular
cd frontend-angular && npm run build

# Validation Docker Compose
docker compose -f docker-compose.dev.yml config --quiet
```
