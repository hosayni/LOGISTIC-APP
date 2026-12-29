# Phase 1 — Rapport de build et smoke test (`qa/01_smoke.md`)

> **Date :** 29 décembre 2026  
> **Révision Git de départ :** `efcfd01`  
> **Règle d'audit :** Tout contrôle non exécuté réellement est marqué `BLOCKED` (jamais `PASS`).

## 1. Résultats globaux par service

| Service | Tests unitaires / intégration | Build | Conteneur healthy (Docker local) | Route Gateway (`admin`) | Erreurs de logs |
|---|:---:|:---:|:---:|:---:|---|
| `config-server` | `0` test détecté (compile OK) | **PASS** (`BUILD SUCCESS`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | — |
| `discovery-server` | `0` test détecté (compile OK) | **PASS** (`BUILD SUCCESS`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | — |
| `api-gateway` | **24 / 24 PASS** | **PASS** (`BUILD SUCCESS`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | Aucun échec |
| `client-service` | **52 / 52 PASS** | **PASS** (`BUILD SUCCESS`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | Aucun échec |
| `shipment-service` | **44 / 44 PASS** | **PASS** (`BUILD SUCCESS`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | Aucun échec |
| `vehicle-service` | **26 / 26 PASS** | **PASS** (`BUILD SUCCESS`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | Aucun échec |
| `driver-service` | **45 / 45 PASS** | **PASS** (`BUILD SUCCESS`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | Aucun échec |
| `tracking-service` | **24 / 24 PASS** | **PASS** (`BUILD SUCCESS`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | Warning bénin : 3 `junit-platform.properties` Kafka |
| `billing-service` | **20 / 20 PASS** | **PASS** (`BUILD SUCCESS`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | Aucun échec |
| `frontend-angular` | **17 / 17 PASS** (8 fichiers Vitest) | **PASS** (`ng build --configuration=production`) | **BLOCKED** — daemon Docker absent | **BLOCKED** — stack locale non lancée | Warning connu : `leaflet` CommonJS |

**Totaux Phase 1 :**
- **Backend Maven :** **235 / 235 tests PASS**, **9 / 9 modules BUILD SUCCESS** (`0` échec, `0` erreur).
- **Frontend Angular :** **17 / 17 tests PASS**, **build production PASS**.
- **Docker Compose local / Eureka / appels Gateway runtime :** **BLOCKED**.

## 2. Preuve du blocage Docker local

Commande exécutée (`docker info --format '{{.ServerVersion}}'` en sandbox puis hors sandbox) :
```text
failed to connect to the docker API at unix:///var/run/docker.sock; check if the path is correct and if the daemon is running: dial unix /var/run/docker.sock: connect: no such file or directory
```
Ressources locales constatées (`free -h`) : `7.6Gi` RAM totale, **`1.9Gi` disponible** (stack complète 14 conteneurs non lançable sur cette session sans daemon Docker et avec < 2 Go libres).
