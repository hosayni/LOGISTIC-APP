# Planification assistée et suivi des livraisons

## Première configuration

1. Dans **Chauffeurs**, sélectionner le compte actif de rôle chauffeur lors de la création ou de la modification d'une fiche. Le compte doit correspondre au conducteur. Vérifier son permis et le temps restant.
2. Dans **Affectations**, ouvrir **Configurer les dépôts**. Sélectionner un code existant ou créer un code stable. Enregistrer le nom et les coordonnées réelles du dépôt. Les scans utilisent le même répertoire. Dans le formulaire de tournée, cocher **Dépôt par défaut** pour conserver le départ sur ce navigateur et ce compte. Le choix est repris à la réception et dans le formulaire d'optimisation. Un dépôt transmis par un lien de scan reste prioritaire. Les codes des sept dépôts historiques restent utilisables avant configuration du GPS.
3. Dans **Nouvelle expédition**, choisir le client actif. Une adresse d'expédition unique préremplit le départ, qui reste modifiable. Les deux champs proposent les adresses d'expédition du client. Si la destination correspond exactement à une seule adresse enregistrée avec position exploitable, la position est reprise à la création.

## Préparation du départ

- Choisir le dépôt et le mode. Les expéditions déjà reçues dans un autre dépôt sont exclues. Les envois sans dépôt connu restent sélectionnables. Vérifier leur provenance avant de confirmer.
- Rechercher une ville, une adresse ou une référence. **Ajouter les résultats** conserve la sélection précédente. Les envois express apparaissent en premier. Le filtre textuel ne détermine pas la zone de desserte.
- Choisir manuellement un chauffeur et un véhicule ou demander une proposition. Pour le premier véhicule compatible par capacité de poids croissante, le système propose le chauffeur habilité ayant le plus de temps disponible. Le serveur contrôle à nouveau les ressources, le permis, les charges et le manifeste à la confirmation.
- En livraison finale, **Optimiser l’ordre des arrêts** reprend la sélection, la capacité et les positions. Compléter les points manquants une fois par expédition. Aucune adresse n'est envoyée à un géocodeur. Vérifier les positions avant optimisation.
- **Appliquer cet ordre à la sélection** conserve la tournée à l'état de préparation. Seul **Lancer la livraison** réserve les ressources. Les missions actives du chauffeur suivent les numéros d'arrêt enregistrés. En cas de synchronisation en attente, vérifier le manifeste avant chargement.
- Les scans de réception, de chargement et de présentation ainsi que la preuve de remise restent des contrôles physiques. Le dernier chargement de chaque expédition déclenche toujours son passage en transit.

## Répartir une sélection en plusieurs tournées

Dans **Affectations**, sélectionner le dépôt, le mode et les envois destinés à la même zone ou au même entrepôt. **Répartir en plusieurs tournées** ouvre une simulation sans réservation. La limite initiale de 25 expéditions par tournée est modifiable. Cliquer sur **Recalculer** après modification.

Le serveur écarte les envois indisponibles et les ressources déjà réservées. Il vérifie le permis, le temps de conduite restant, le statut des ressources et le résultat du contrôle documentaire. Les expéditions express passent en premier. Pour chaque groupe de priorité, il commence par les charges lourdes puis rapproche les arrêts dont les positions sont connues. Chaque véhicule et chaque compte conducteur ne sont proposés qu'une fois. Les déplacements et temps d'arrêt ne sont pas estimés dans cette simulation. Vérifier le secteur desservi et la durée des trajets.

1. Examiner les arrêts et les expéditions sans tournée. Les suggestions dépendent de la sélection, y compris si le filtre de recherche a changé.
2. Décocher les tournées à reporter ou modifier les binômes. Les doublons et permis incompatibles bloquent la confirmation.
3. Confirmer les tournées choisies. Le serveur revalide chaque affectation séparément. Une tournée confirmée reste réservée si une autre est refusée. Un incident réseau interrompt les envois suivants pour éviter de rejouer une commande incertaine.
4. Vérifier les résultats puis fermer la fenêtre. Les envois écartés, refusés ou reportés restent disponibles pour une nouvelle sélection si leur état le permet. Vérifier les affectations en attente avant tout nouvel envoi.

## Échecs

| Motif | Traitement |
|---|---|
| Absence | Date choisie, demain par défaut |
| Paiement indisponible | Date convenue obligatoire |
| Adresse incorrecte | Correction dans **Traiter** et nouvelle date. L'ancienne position est effacée |
| Dommage | Contrôle physique et nouvelle date, ou retour expéditeur |
| Refus ou troisième échec | Retour expéditeur en cours jusqu'aux scans de restitution |

Pour une reprise en tournée, scanner chaque colis avec **Réception au dépôt** au centre d'origine. La réservation reste bloquée si une pièce manque, si un contrôle reste ouvert ou si la date n'est pas atteinte. Les anciens échecs sans date enregistrée côté expéditions demandent une vérification manuelle du motif et de la date. Pour un retour expéditeur, utiliser les opérations de retour dédiées.

## Indicateurs et déploiement

Mettre à jour ensemble Gateway, Shipment, Driver, Billing et Angular. Les profils locaux utilisent Hibernate avec mise à jour du schéma. Prévoir les colonnes de reprise et de position sur shipments, stop_number sur assignments, la table dispatch_hubs et les compteurs failed_count et dated_deliveries sur daily_report pour un schéma géré séparément.

Les indicateurs proviennent des changements de statut du jour. Une même expédition est comptée une fois par indicateur et peut avoir un échec puis une livraison. Un retard correspond à un événement DELAYED ou à une remise après la date estimée. Le taux porte sur les remises dont la date prévue est connue. Les encaissements de factures en MAD sont comptés séparément.

Le rapport manuel actualise la journée courante. Spring Batch recalcule la veille à 00 h 05, heure du serveur. Utiliser le même fuseau dans les services. Billing doit joindre Shipment via Eureka. Un échec de récupération empêche le remplacement du rapport. Les rapports antérieurs ne sont pas recalculés rétroactivement.

## Vérification

- Exécuter les tests Maven dans api-gateway, shipment-service, driver-service et billing-service.
- Dans frontend-angular, compiler la version de production puis lancer les tests Angular et Playwright sur e2e/dispatch-assiste.spec.ts. Ce test utilise des réponses HTTP simulées.
- Pour la recette intégrée, tester deux chauffeurs sur une même ressource, un transfert, un échec avec restitution partielle, une livraison COD, le suivi RabbitMQ et Kafka, et le rapport après minuit. Vérifier la concordance entre l'envoi, les missions, la facture et le CSV.

### Test local avec cinq services

Le script `scripts/test_dispatch.py` démarre les JAR de Shipment, Driver, Vehicle, Tracking et Billing sur des ports locaux. Il utilise des schémas PostgreSQL temporaires, RabbitMQ et Kafka dans des conteneurs Docker isolés, sans téléchargement implicite. Préparer Maven, le JDK, Python 3 et Docker. Les images locales attendues sont `postgres:16-alpine`, `rabbitmq:3.13-management-alpine` et `apache/kafka:3.9.1`. Pour utiliser une autre version locale, définir la variable `QA_KAFKA_IMAGE`. Le test a aussi été exécuté avec `apache/kafka:3.7.0`.

Depuis la racine du dépôt, en PowerShell

```powershell
foreach ($service in 'driver','shipment','vehicle','tracking','billing') {
    mvn -f "$service-service/pom.xml" package
    if ($LASTEXITCODE) { throw "Compilation ou tests en échec pour $service" }
}
python scripts/test_dispatch.py
```

Le scénario injecte deux expéditions fictives dans la base temporaire, compare deux propositions avec une tournée regroupée, puis confirme cette dernière. Il vérifie les numéros d'arrêt, le blocage des doublons, les scans, un échec pour adresse incorrecte, la réception RabbitMQ, le résultat Kafka Streams et le recalcul du rapport Spring Batch. Les appels ciblent directement les services avec des en-têtes de test. La passerelle, l’authentification réelle, le paiement et l’envoi d’e-mails restent hors de ce test.
