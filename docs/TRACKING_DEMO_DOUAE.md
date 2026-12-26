# Démonstration Tracking V2 — ZOUIZINE DOUAE

Périmètre des étapes 5.1, 5.2 et 5.3 du dépôt LOGISTIC-APP.

## Architecture

```mermaid
flowchart LR
    GPS[Simulateur / véhicule] -->|POST télémétrie JWT| GW[API Gateway]
    GW --> TS[Tracking service]
    TS -->|clé vehicleId| K[Kafka]
    K -->|consommateur GPS| TS
    TS --> DB[(PostgreSQL)]
    TS --> GEO[Géofences et ETA]
    GEO --> OSRM[OSRM]
    GEO -->|entrée / sortie / ETA| K
    K --> STREAMS[Kafka Streams : retards]
    STREAMS --> DB
    WEB[Angular / Leaflet] -->|GET + SSE par token| GW
```

Le stockage Tracking existant repose sur PostgreSQL et JPA. MongoDB fait partie de l'infrastructure générale. Le token public contient 256 bits aléatoires et seul son SHA-256 est conservé en base. Son expiration est calculée à partir de la date de livraison, après 14 jours. Le DTO public expose le statut, les dates et les positions autorisées, sans adresse, commentaire, identifiant véhicule ou code de suivi interne.

## Préparation locale

Depuis la racine du dépôt, démarrer l'infrastructure selon le README et les services via le fichier Compose approprié à l'environnement. Sur une machine qui héberge déjà d'autres projets, conserver leurs conteneurs et leurs volumes et utiliser des ports et des noms de projet distincts.

```powershell
mvn -f tracking-service/pom.xml test
mvn -f api-gateway/pom.xml test
npm --prefix frontend-angular ci
npm --prefix frontend-angular run build
docker compose -f docker-compose.yml config --quiet
docker compose -f docker-compose.dev.yml config --quiet
```

Pour les tests manuels, Gateway utilise le port 8080 et Angular le port 4200. La configuration habituelle utilise Eureka. La validation isolée a utilisé les applications Spring Boot en local avec un routage Gateway HTTP direct vers Tracking, Kafka et PostgreSQL en conteneurs Docker et MongoDB vérifié par ping.

## Démonstration devant le jury

1. Se connecter avec un compte administrateur ou chauffeur de l'environnement de démonstration. Dans le module Tracking, rechercher un colis connu. Bouton « Créer un lien public », puis ouvrir le lien dans une fenêtre privée.
2. Créer deux zones par API (entrepôt et destination) avec un compte administrateur, selon les coordonnées du scénario.
3. Lancer le simulateur PowerShell avec un JWT du chauffeur, l'identifiant de l'expédition et celui du véhicule.

```powershell
.\tracking-service\scripts\simulate-gps.ps1 -Jwt $jwt -ShipmentId 1 -VehicleId 7
```

4. Vérifier le marqueur Leaflet, la mise à jour automatique par EventSource et l'indication de connexion. Dans les outils réseau, observer les événements `tracking` et les commentaires heartbeat toutes les 25 secondes.
5. Présenter deux positions à l'intérieur d'une zone, puis deux à l'extérieur. Une seule position contradictoire est insuffisante. Observer les transitions et les topics Kafka.
6. Configurer une destination pour observer l'ETA dynamique. Le routage OSRM est interrogé au maximum toutes les 30 secondes par expédition. En cas d'indisponibilité, la distance Haversine est convertie en durée à 40 km/h.
7. Démontrer un retard en donnant une date prévue dépassée, ou une ETA dynamique postérieure à la date promise. La fenêtre de déduplication est de 30 minutes par expédition et statut. L'alerte existante est actualisée à l'issue de la fenêtre.
8. Enregistrer le statut DELIVERED. La carte publique masque les coordonnées. Le lien cesse d'être accessible 14 jours après livraison.

## Endpoints

| Méthode | Route | Accès |
|---|---|---|
| POST | /api/tracking/events | ADMIN, DRIVER |
| GET | /api/tracking/shipment/{id}/summary | JWT |
| POST | /api/tracking/shipment/{id}/public-token | ADMIN, DRIVER |
| GET | /api/tracking/public/{token} | Token public |
| GET | /api/tracking/public/{token}/stream | Token public |
| POST | /api/tracking/telemetry | ADMIN, DRIVER |
| POST | /api/tracking/geofences | ADMIN |
| GET | /api/tracking/geofences | ADMIN |
| GET | /api/tracking/delays | ADMIN |

Exemple de télémétrie (date UTC actuelle ou passée).

```json
{
  "vehicleId": 7,
  "shipmentId": 1,
  "lat": 33.5731,
  "lng": -7.5898,
  "speedKmh": 35,
  "recordedAt": "2026-12-26T12:00:00Z"
}
```

Exemple de destination géolocalisée.

```json
{
  "name": "Destination demo",
  "kind": "DESTINATION",
  "shipmentId": 1,
  "latitude": 33.60,
  "longitude": -7.59,
  "radiusMeters": 100
}
```

Topics utilisés : `tracking.vehicle.telemetry.v1`, `tracking.geofence.entered.v1`, `tracking.geofence.exited.v1`, `tracking.eta.updated.v1`, et les topics V1 de suivi et retard. La télémétrie est partitionnée par véhicule ; les transitions et ETA sont partitionnées par expédition. Un timestamp GPS inférieur ou égal au dernier timestamp accepté est ignoré.

## Tests reproductibles

Le script HTTP nécessite une pile locale de démonstration isolée. Il crée une expédition de test et deux zones avec des coordonnées d'exemple sans utiliser de données client réelles.

```powershell
python tracking-service/scripts/verify-v2.py
```

Il utilise les comptes démo existants du Gateway. Les variables `TRACKING_ADMIN_PASSWORD`, `TRACKING_CLIENT_PASSWORD` et `TRACKING_GATEWAY` permettent d'adapter le scénario. Les mots de passe et les tokens ne sont pas affichés dans les résultats.

## Preuves de validation — 26 décembre 2026

- Étape 5.1 : 14 tests Maven Tracking et 2 Gateway réussis, build Angular production réussi. Commit `3c43828`. [CI réussie](https://github.com/hosayni/LOGISTIC-APP/actions/runs/51966717326).
- Étape 5.2 : 14 tests Maven Tracking et 2 Gateway réussis, build Angular production réussi. Commit `41c1170`. [CI réussie](https://github.com/hosayni/LOGISTIC-APP/actions/runs/51966974038).
- Étape 5.3 : 20 tests Maven Tracking réussis (dont 7 TrackingTopologyTest, 4 TrackingServiceTest, 4 TrackingV2Test, 5 JwtServiceTest) et 2 Gateway réussis. Build Angular production réussi. Les nouvelles assertions couvrent le token, le masquage, l'expiration, Haversine, l'hystérésis, le fallback, le délai de 30 minutes et les événements désordonnés.
- Validation Docker Compose principale et dev réussie. MongoDB : `{ ok: 1 }`. Kafka Streams : état RUNNING après déclaration explicite des topics sources.
- Exécution HTTP réelle du scénario `verify-v2.py`, code de sortie 0. Résultats obtenus : login 200, création de suivi 201, lecture privée sans JWT 401, génération token 200, lecture publique 200, token invalide 404, géofence sans rôle admin 403, deux zones 201, liste 200, coordonnées invalides 400, télémétrie sans JWT 401 et client 403, télémétrie autorisée 202, positions anciennes et dupliquées ignorées, entrée/sortie confirmées, ETA source OSRM, SSE initial et heartbeat reçus, livraison 201, coordonnées publiques nulles, route Angular 200.
- Les services existants des autres projets et leurs données ont été conservés.

## Limites de l'environnement

Le service OSRM public et les tuiles OpenStreetMap sont gratuits et soumis aux conditions et capacités de leurs opérateurs. Une instance OSRM dédiée peut être configurée avec `tracking.osrm.url`. Le build Angular signale une dépendance CommonJS pour Leaflet ; le build aboutit. La vérification HTTP de la route Angular confirme que le serveur sert la page ; l'inspection visuelle de la carte et la démonstration navigateur restent à effectuer en présentation.
