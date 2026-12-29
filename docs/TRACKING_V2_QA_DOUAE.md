# Tracking V2 — diagnostic QA Azure et intégration locale

**Responsable Tracking : ZOUIZINE DOUAE**
**Date du contrôle : 26 décembre 2026**
**Branche : fix/tracking-v2-integration-douae**
Base : main, commit `9b60785`. La PR #8 est déjà fusionnée.

## Incident Azure : SL-C5DEB6B4

Reproduction réelle dans Chrome après connexion avec le bouton démo ADMIN.

| Requête réelle via Azure | Résultat |
|---|---|
| POST /api/auth/login | 200 |
| GET /api/shipments/tracking/SL-C5DEB6B4 | 200, expédition 2, CREATED, date prévue 2026-12-27 |
| GET /api/tracking/code/SL-C5DEB6B4/summary | 503, requestId 2fd8d75d-175 |
| GET /api/tracking/code/SL-C5DEB6B4 | 503, requestId 2d851b17-176 |
| GET /api/tracking/delays | 503 |
| GET /api/tracking/public/<token inexistant valide> | 503 au lieu de 404 |

Le navigateur affiche « Impossible de récupérer les informations du colis ». Les connexions ADMIN, CLIENT et DRIVER fonctionnent et les trois rôles accèdent à la page Tracking. Le bouton d'alerte de retard est réservé à ADMIN.

La réponse 503 provient de la chaîne Gateway/Tracking. Même une route publique exemptée de JWT échoue. La requête d'expédition valide prouve que le code existe dans le service Shipment. Le Gateway utilise `lb://tracking-service` et Eureka. Le statut 503 est compatible avec une instance Tracking absente ou indisponible dans le load balancer. La raison exacte de cette indisponibilité ne peut pas être confirmée avec les journaux publics disponibles.

Le [journal du déploiement Azure](https://github.com/hosayni/LOGISTIC-APP/actions/runs/51976790410/job/160703892285) indique `Container smartlogistics-tracking-service Running` et `API Gateway est UP !`. Le workflow `.github/workflows/deploy.yml` contrôle explicitement la santé du Gateway, sans démontrer celle de Tracking. Aucun accès SSH Azure n'a été utilisé. Le 503 en production reste une action d'intégration collective en attente du diagnostic VM et du déploiement autorisé.

### Vérifications à transmettre au responsable DevOps

Exécuter sur la VM, avec les accès autorisés du responsable :

```sh
docker compose -f docker-compose.prod.yml --env-file .env.prod ps tracking-service
docker inspect --format '{{.State.Status}} {{.State.Health.Status}} {{.State.OOMKilled}} {{.RestartCount}}' smartlogistics-tracking-service
docker logs --tail 200 smartlogistics-tracking-service
curl -i http://127.0.0.1:8085/actuator/health
curl -fsS -H 'Accept: application/json' http://127.0.0.1:8761/eureka/apps/TRACKING-SERVICE
docker logs --tail 200 smartlogistics-api-gateway
```

Vérifier le statut Eureka UP, l'adresse et le port de l'instance, la connexion PostgreSQL, le broker Kafka, les redémarrages/OOM et l'accessibilité du service depuis Gateway. Ajuster la configuration collective uniquement après confirmation de la cause. HTTPS est indispensable pour le GPS natif sur l'adresse IP publique. Le test Chrome constate `window.isSecureContext=false` sur Azure HTTP.

## Défaut fonctionnel distinct corrigé dans Tracking

Shipment publie déjà les événements de création et de changement de statut sur l'exchange RabbitMQ `logistics.notifications.exchange`. Il possède sa propre notification et son consumer. Avant cette correction, Tracking ne consommait pas ces événements et ne créait sa synthèse que par POST /api/tracking/events.

La correction dans Tracking :

- Une queue durable dédiée `tracking.shipment.events.v1`, liée à `notification.shipment.#`. Les queues des notifications existantes sont préservées.
- Les événements originaux créent et actualisent l'historique Tracking, avec déduplication par expédition, statut et timestamp. Les événements de livraison masquent les coordonnées dans le DTO public.
- La recherche par code synchronise une expédition existante via l'API Shipment et récupère ses notifications d'origine disponibles. Cela permet la récupération d'une expédition créée avant l'installation de la queue.
- Les configurations Compose ne modifient que les blocs tracking-service, pour connecter RabbitMQ et les API existantes Shipment et Driver.
- Les requêtes de télémétrie DRIVER sont vérifiées auprès des affectations actives du chauffeur; ADMIN conserve le scénario de simulation. Une expédition livrée ou annulée refuse les nouvelles positions.
- Angular affiche carte GPS privée, rafraîchissement automatique, bouton de copie du lien public, gestion des zones et simulateur identifié. Le chauffeur peut démarrer ou arrêter le GPS uniquement avec un contexte navigateur sécurisé et une affectation active.

Deux mini-commits : `49cda18` et `79c3e27`. Les services Shipment, Client, Driver et Gateway conservent leur code.

## Tests réellement exécutés

- Maven Tracking : 21 tests réussis, dont un nouveau test HTTP/JPA de synchronisation, historique, livraison et rediffusion d'une notification.
- Angular : build production réussi et test unitaire réussi.
- Docker Compose : validation de configuration réussie.
- CI [79c3e27](https://github.com/hosayni/LOGISTIC-APP/actions/runs/51979579551) : succès. La CI du commit précédent a échoué sur driver-service lors de la résolution Maven Central HTTP 429, puis la CI suivante a réussi. Aucun code driver-service modifié.
- Pile QA locale réelle : PostgreSQL, Kafka et RabbitMQ Docker isolés; applications Client, Shipment, Tracking, API Gateway issues du même main et des corrections Tracking, exécutées localement. Le Gateway local a utilisé les routes HTTP directes et le mode de session local pour isoler l'intégration fonctionnelle; Eureka et Redis restent des éléments de la vérification de production.
- Santé Tracking locale : `UP`, PostgreSQL UP, RabbitMQ UP. Kafka Streams RUNNING.
- Script `tracking-service/scripts/verify-shipment-integration.py --confirm-demo` exécuté avec succès (code retour 0). L'expédition QA `SL-EFE5C3F9` (id 1, créée via Shipment sur la base dédiée) est apparue automatiquement dans Tracking via RabbitMQ, vérifiée par l'endpoint ID qui ne déclenche pas la réconciliation par code. ADMIN, CLIENT et DRIVER ont lu l'historique; 404 pour code absent, 401 sans JWT, 403 pour les opérations non autorisées. Les statuts ASSIGNED, PICKED_UP, IN_TRANSIT, OUT_FOR_DELIVERY et DELIVERED proviennent de Shipment. Géofences entrée/sortie confirmées, GPS ancien/dupliqué ignoré, ETA source OSRM, SSE message de déplacement et heartbeat reçus, alerte retard détectée, GPS masqué après livraison, télémétrie terminale 409.

Le test CI utilise un serveur HTTP de contrat Shipment et une base H2 pour reproduire une synthèse initialement absente; le scénario local complet utilise les vrais services et brokers.

## Démonstration jury

1. Créer un client et une expédition uniquement de démonstration depuis les formulaires de l'application.
2. Rechercher son code dans Suivi; montrer que le statut CREATED apparaît automatiquement par RabbitMQ.
3. Faire évoluer le statut depuis Expéditions; observer l'historique et la carte privée (actualisation toutes les cinq secondes).
4. En ADMIN, créer une zone WAREHOUSE et une DESTINATION avec coordonnées fictives, rayon 100 m. Créer et copier le lien public, ouvrir dans une fenêtre distincte.
5. En DRIVER, sur une affectation active et via HTTPS ou localhost, accepter le partage GPS, puis l'arrêter. En environnement de démonstration, ADMIN peut confirmer que le colis est fictif et lancer le simulateur.
6. Montrer le marqueur public mis à jour par SSE, les deux positions consécutives dans chaque zone et l'ETA OSRM ou Haversine.
7. Créer un scénario avec date prévue dépassée pour visualiser l'alerte dans l'interface ADMIN.
8. Passer le statut à DELIVERED dans Expéditions; la position publique disparaît et toute nouvelle télémétrie est refusée.

Les captures et le journal de vérification réelle sont conservés localement sous `tracking-service/target/qa-evidence/`. Des données de démonstration distinctes ont été créées sur Azure (client id 1, expédition id 1, `SL-147D4C28`), sans modifier l'expédition de test du responsable `SL-C5DEB6B4`. Le scénario de cette expédition démo Azure a été interrompu au premier 503. Il doit être repris après rétablissement du service et déploiement des corrections.

### Vérification navigateur locale complémentaire

Chrome a créé une deuxième expédition de démonstration, SL-8F56235A, depuis le vrai formulaire Angular. Recherche Tracking, création de géofences, génération et copie du lien, six positions du simulateur, carte publique desktop et mobile, vérification des interfaces CLIENT et DRIVER, effacement et recherche vide ont réussi. Aucune exception JavaScript détectée. Le test local n'incluait pas de route Driver; la recherche d'affectation a donc renvoyé 404 et le bouton GPS réel est resté désactivé. La géolocalisation réelle d'un chauffeur affecté doit être vérifiée collectivement en HTTPS.

Le main a évolué avec la fusion de Driver V2 (a8b0645). Le seul conflit de la PR concernait le composant Tracking Search. La navigation par paramètre code du module Driver a été conservée dans Tracking lors de la mise à jour de la branche.