# Tracking V3 — démonstration locale

## Périmètre

Le centre de simulation utilise exclusivement les expéditions fictives créées côté Tracking, identifiées par `DEMO-V3-…`. Chaque scénario possède un identifiant indépendant, un véhicule déclaré, un itinéraire enregistré et deux géofences. Les endpoints de création et de supervision sont accessibles à ADMIN lorsque `TRACKING_DEMO_ENABLED=true` est configuré dans un environnement de démonstration isolé. Ce mode est désactivé par défaut.

La simulation réutilise `POST /api/tracking/telemetry`. Kafka reçoit les points, puis le consommateur enregistre les positions acceptées dans PostgreSQL et appelle le traitement existant des géofences et de l'ETA. Le flux privé SSE authentifié `GET /api/tracking/shipment/{id}/gps/stream` renvoie les positions confirmées. L'historique GPS `GET /api/tracking/shipment/{id}/gps` est réservé à ADMIN. Le suivi public conserve son contrat et masque la position après livraison.

OSRM calcule le trajet routier Casablanca–Rabat. En cas d'indisponibilité, le trajet approximatif est explicitement présenté comme secours. L'ETA est recalculée par le serveur et converge lors de l'entrée dans la géofence de destination. L'accélération concerne le déplacement fictif, tandis que l'ETA serveur est exprimée en temps routier.

## Lancement de validation

Utiliser des bases et un broker dédiés à la démonstration. Démarrer Tracking avec les variables de configuration existantes `DB_URL`, `DB_USER`, `DB_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`, `JWT_SECRET` et `TRACKING_DEMO_ENABLED=true`. Le Gateway et le Client Service conservent leur implémentation existante. Le Gateway doit acheminer `/api/tracking/**` vers l'instance de test, et l'interface Angular doit utiliser cette même API. L'authentification doit provenir du compte ADMIN de l'environnement local.

Pour exécuter les tests automatisés depuis la racine du worktree :

```powershell
mvn.cmd -f tracking-service/pom.xml test
npm.cmd --prefix frontend-angular run build
npm.cmd --prefix frontend-angular test -- --watch=false
```

Le vérificateur HTTP refuse les adresses non locales et crée une expédition fictive avec un véhicule identifié. Adapter le port si nécessaire.

```powershell
$env:TRACKING_GATEWAY = 'http://127.0.0.1:28080'
python tracking-service/scripts/verify-v3.py
```

## Parcours jury

1. Se connecter en ADMIN et ouvrir Suivi temps réel. Créer une expédition de démonstration avec un véhicule identifié.
2. Montrer la source de l'itinéraire, le trajet routier, les géofences de Casablanca et Rabat et la connexion SSE. Lancer la simulation à ×120 ou ×240.
3. Observer la vitesse, la distance restante, la progression calculée à partir du GPS confirmé, les segments parcourus et restants et l'ETA serveur. Faire une pause et reprendre.
4. Attendre la confirmation d'entrée dans la géofence de Rabat, puis confirmer la livraison. Le journal de livraison s'actualise.
5. Actualiser l'historique GPS et lire le trajet enregistré ou déplacer le curseur. Revenir au direct pour afficher la dernière position.
6. Créer un nouveau scénario « Retard prévu » avec un autre véhicule. Vérifier la supervision des scénarios et les alertes de retard. Après livraison, l'alerte correspondante est résolue.
7. Dans la recherche de colis, retrouver le code de démonstration et ouvrir le lien public ; constater que la position est masquée pour une expédition livrée.

## Résultats locaux du 26 décembre 2026

- Backend Maven : 23 tests réussis, avec Kafka embarqué, sécurité, historiques, géofences, SSE, ETA et alertes.
- Angular : compilation de production réussie, 7 tests réussis.
- Pile QA locale : PostgreSQL 16 et Kafka 3.9.1 isolés ; Gateway et Client Service inchangés ; routes directes et sessions JWT locales pour le test (Eureka et Redis hors périmètre de cette validation).
- OSRM réel : 1 108 points de géométrie. Le mode de secours est testé en désactivant le service de routage dans le test d'intégration.
- Simulation HTTP : authentification ADMIN/CLIENT, refus d'accès, six positions distinctes persistées, doublon rejeté, entrée/sortie des zones, SSE, ETA à l'arrivée, alerte de retard, livraison, résolution de l'alerte et masquage public vérifiés.
- Chrome : connexion, itinéraire OSRM, démarrage, pause, reprise, arrivée, livraison, historique, replay et largeur mobile vérifiés.

Les preuves locales (journaux, captures desktop/mobile et résultats SQL/Kafka) sont conservées sous `tracking-service/target/qa-evidence/`. Aucun jeton d'accès ne doit être copié dans une PR. Les exemples restent des données de démonstration. La supervision affiche les scénarios persistés ; chaque onglet pilote un seul scénario à la fois. Le rafraîchissement de l'historique est explicite, le direct utilise SSE.

Aucune intervention de production ni déploiement Azure ne font partie de cette validation.
