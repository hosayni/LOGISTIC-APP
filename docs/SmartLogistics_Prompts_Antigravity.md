# Prompts l Antigravity : SmartLogistics

Kifach tkhdem: 7ell l-projet f Antigravity, w sift les prompts **wa7ed b wa7ed b tartib**. F kol conversation jdida, lsse9 l-prompt 0 l-awwel. Dir `git init` + commit 9bel ma tbda.

---

## Prompt 0 : contexte (lsse9o f l-awwel dyal kol conversation)

```
Projet SmartLogistics : microservices Spring Boot (api-gateway, client, shipment, vehicle, driver, tracking, billing, config, discovery) + Angular. Lis README, docs/ et docker-compose.yml avant toute action. docs/AUDIT_SMART_LOGISTICS.md peut être périmé : le code fait foi.

Lancement : docker compose up -d --build. UI http://localhost:4200, gateway http://localhost:8080, Mailpit http://localhost:8025.
Comptes de démo (local uniquement) : admin@smartlogistics.com/admin123, client@smartlogistics.com/client123, driver@smartlogistics.com/driver123.

Règles :
- Ne jamais dire "OK" sans preuve (capture, requête + code HTTP + réponse, ligne de log ou requête SQL).
- Résultats possibles : PASS, FAIL, BLOCKED (avec la raison). Un test non exécuté est BLOCKED, pas PASS.
- En mode QA, ne modifie pas le code. En mode FIX, un bug = un commit + un test.
- Ne supprime ni n'affaiblis un test pour le faire passer.
- Données de test préfixées QA-.
```

## Prompt 1 : build et smoke test

```
Mode QA. 
1. Lance `mvn -f <service>/pom.xml test` pour les 9 services, puis `npm ci && npm run build && npx ng test --watch=false` dans frontend-angular.
2. docker compose up -d --build ; vérifie que chaque conteneur est healthy et que tous les services sont enregistrés dans Eureka.
3. Appelle via la gateway au moins un endpoint de chaque service avec le token admin.
Livrable : qa/01_smoke.md (tableau service | tests | healthy | route gateway | erreurs de logs).
```

## Prompt 2 : corriger les bugs connus

```
Mode FIX. Pour chaque point : d'abord écris un test qui reproduit le problème, puis corrige. Si tu ne reproduis pas, dis-le et ne change rien.
B1 CodController.handover : un DRIVER ne peut remettre que son propre compte DRIVER:{son id chauffeur, celui écrit à la collecte}. Autre id => 403. La gateway n'envoie que X-User-Id : résous le lien userId -> driverId proprement.
B2 usedDrivingMinutesToday n'est jamais remis à zéro : calcule-le à partir des shifts du jour (fuseau Africa/Casablanca).
B3 Annulation d'une mission de tournée : revenir à CREATED si aucun colis n'a été scanné RECEIVE, sinon AT_HUB. La commande reste annulable par le client quand elle est CREATED.
B4 Ajouter le bouton "Annuler la mission" (ADMIN) avec motif et confirmation.
B6 Un CLIENT ne peut modifier ni companyId ni email via PUT /api/clients/{id} ; vérifier la propriété par userId.
B8 Masquer "Simuler paiement" en production.
B9 GET /api/route-plans/{id} : un chauffeur ne voit que ses tournées.
P0-7 Rendre le compte utilisateur obligatoire à la création d'un chauffeur.
P0-9 Supprimer les ICE/IF/RC fictifs par défaut en production : échec au démarrage s'ils manquent.
P0-10 Activer SPRING_PROFILES_ACTIVE=prod dans docker-compose.prod.yml, créer le premier admin depuis des variables d'environnement, désactiver sandbox et démo tracking en prod. Vérifie que la config prod (ddl-auto validate + Flyway) démarre réellement.
P0-12 Ajouter HTTPS (reverse proxy Caddy ou Traefik avec Let's Encrypt) pour la prod.
Termine par tous les tests et un résumé des fichiers modifiés.
```

## Prompt 3 : UI/UX et nettoyage

```
Mode FIX, frontend uniquement, sans changer les contrats API. Garde le design system existant (couleurs, composants, mode sombre).
1. Dashboard chauffeur : le titre de la carte "Mes missions" est invisible (texte foncé sur fond foncé). Vérifie tous les contrastes en clair et sombre (WCAG AA).
2. Retirer des écrans le jargon technique (RabbitMQ, Outbox, backend, endpoint).
3. Écran COD : remplacer la saisie des ID (valeur par défaut 1) par une recherche par code de suivi et des listes.
4. Scan : préremplir hub et tournée depuis la mission du chauffeur.
5. Séparer "Tournées" et "Chauffeurs" ; découper drivers-page et shipment-list en petits composants.
6. Page CLIENT "Mon profil et adresses" avec les API existantes.
7. Chaque liste : états chargement, vide, erreur avec "Réessayer" ; boutons visibles seulement si l'action est autorisée.
Vérifie en 390px et 1366px, clair et sombre, avec captures avant/après. Build et tests verts.
```

## Prompt 4 : QA acteur ADMIN

```
Mode QA avec le navigateur. Connecte-toi en admin et teste CHAQUE écran, bouton, filtre et formulaire (cas valide + invalide) :
Utilisateurs (créer, modifier, désactiver, ne pas pouvoir se désactiver soi-même) ; Clients (CRUD, adresses, lier le compte) ; Véhicules (CRUD, documents, document expiré, maintenance) ; Chauffeurs (créer avec compte lié, permis expiré) ; Expéditions (créer, étiquettes PDF/ZPL, import CSV valide et avec erreurs, COD, annulation, retours approuver/clôturer) ; Tournées (livraison finale et transfert inter-hubs, capacité dépassée, véhicule non conforme, réaffectation, secours, annulation) ; Scan (RECEIVE, LOAD, HUB_RECEIVE, retour, MISSING/DAMAGED/RESOLVED, double scan, mauvais hub) ; Suivi ; Facturation (créer, émettre, PDF, avoir, confirmer paiement avec et sans preuve, COD remise -> banque -> reversement, rapports CSV) ; Tableau de bord (chaque chiffre comparé à la base).
Livrable : qa/02_admin.md : ID | fonctionnalité | sous-fonctionnalité | étapes | attendu | obtenu | PASS/FAIL | preuve.
```

## Prompt 5 : QA acteur CLIENT

```
Mode QA. 
1. Inscris un NOUVEAU client QA : il doit pouvoir créer une expédition immédiatement (profil créé automatiquement).
2. Teste : devis, création PREPAID et COD, plusieurs colis, champs invalides, double clic (pas de doublon), étiquette, liste/filtres, détail et historique, annulation (CREATED oui, après affectation non), demande de retour, notifications, suivi, factures (PDF, preuve de virement), profil/adresses, déconnexion, expiration du token.
3. Vérifie qu'il ne voit que ses données.
Livrable : qa/03_client.md, même format. Liste à part les fonctions attendues mais absentes de l'interface.
```

## Prompt 6 : QA acteur CHAUFFEUR (mobile 390px)

```
Mode QA. Crée un nouveau chauffeur lié à un compte, une tournée COD avec 2 colis, puis connecte-toi avec lui.
Teste : dashboard, mes missions, clock-in/pause/clock-out, temps restant (fais plusieurs shifts sur deux jours), scan de livraison (1 colis sur 2 => clôture refusée), OTP (bon, faux, expiré, sans email destinataire), photo ePOD (fichier non image, trop grand), montant COD exact / faux, échec puis 2e tentative, refus => retour, incident, historique, remise COD au dépôt, GPS, coupure réseau pendant la clôture (pas de double encaissement).
Livrable : qa/04_driver.md, même format.
```

## Prompt 7 : QA DESTINATAIRE et scénarios de bout en bout

```
Mode QA. Le destinataire n'a pas de compte : teste le lien public de suivi (valide, faux token, expiré, position masquée après livraison) et l'email OTP dans Mailpit.
Puis exécute ces scénarios complets et vérifie après CHAQUE étape le statut dans shipment, driver, tracking, billing et l'UI :
S1 COD 2 colis : création -> tournée -> réception -> chargement -> scan livraison -> OTP -> encaissement -> facture -> remise -> banque -> reversement -> paiement facture.
S2 PREPAID sans paiement : note si la livraison est possible (règle métier manquante).
S3 Échec deux fois -> retour -> RETURNED -> vérifier la facturation.
S4 Refus destinataire.
S5 Annulation de mission puis réaffectation ; puis annulation par le client.
S6 Transfert inter-hubs puis livraison finale.
S7 Panne du chauffeur -> secours avec rescan des colis.
S8 Deux admins affectent la même expédition en même temps.
Contrôle la logique métier : montants (devis = facture ? TVA ?), statuts impossibles, chauffeur/véhicule libérés, COD attendu = encaissé = déposé = reversé.
Livrable : qa/05_e2e.md avec un tableau des statuts par étape.
```

## Prompt 8 : sécurité (accès croisés)

```
Mode QA, en local uniquement. Crée 2 clients et 2 chauffeurs avec des données distinctes. Avec curl via la gateway, pour chaque endpoint de chaque controller, teste : sans token, token expiré, autre client, autre chauffeur, mauvais rôle. Attendu 401/403, jamais de données d'autrui.
Teste en priorité : headers X-User-Id / X-User-Role / X-Client-Id falsifiés ; COD handover d'un autre chauffeur ; route-plans d'un autre ; documents véhicules ; PUT profil avec companyId ; endpoints /internal/ ; token après logout et après désactivation ; 30 logins par seconde (429 attendu) ; Redis arrêté puis token révoqué.
Livrable : qa/06_security.md : matrice endpoint x rôle avec codes HTTP.
```

## Prompt 9 : liaison entre microservices

```
Mode QA. Dresse d'abord le schéma réel des appels (REST/Feign, RabbitMQ, Kafka) à partir du code, avec producteur et consommateur de chaque événement. Signale tout événement sans consommateur et tout consommateur sans producteur.
Puis teste chaque liaison, et la panne : arrête tour à tour rabbitmq, kafka, redis, shipment, vehicle, billing, driver pendant une opération, redémarre, vérifie : aucune donnée perdue, pas de doublon, pas d'état incohérent, message clair dans l'UI. Vérifie outbox FAILED, DLQ, et qu'une panne RabbitMQ de plus de 30 secondes ne fait pas perdre la facture.
Livrable : qa/07_integration.md.
```

## Prompt 10 : rapport final

```
Lis tous les fichiers qa/*.md. Produis qa/RAPPORT_FINAL.md : total PASS/FAIL/BLOCKED par acteur et par service ; bugs classés P0/P1/P2 avec reproduction ; fonctionnalités manquantes (séparées des bugs) ; verdict GO / NO-GO pour la production avec les conditions. Ne transforme aucun BLOCKED en PASS.
```
