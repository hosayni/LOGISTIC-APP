# SmartLogistics : résultat dyal l-vérification (29/12/2026)

## 0. L-khoulassa

L-kheddma mzyana f l-akthariya dyal P0, **walakin l-app mazal ma-wajdach l production**. 3 7wayej khasshom yt-sel7o l-awwel:
1. chauffeur y9der y-déclarer remise COD b smiya dyal chauffeur akhor ;
2. heures de conduite ma kat-rj3ch l 0, donc chauffeur ghaywelli bloqué ;
3. config prod : comptes démo + sandbox paiement actifs, w bla HTTPS.

**Kifach t-vérifia**

| Vérification | Résultat |
|---|---|
| Build Angular | ✅ Réussi (warning Leaflet) |
| Tests Angular | ✅ 17/17 (nefs l-adad li f l-md) |
| Build / tests backend | ❌ **Ma t-darch** : Maven Central bloqué hna. Lancer `mvn test` f kol service wla chouf l CI |
| Exécution Docker end-to-end | ❌ Ma t-darch |
| UI | Screenshots dyal build Angular b API simulée (données khawya) |
| Code | Lecture ciblée (controllers, sécurité, flows principaux), machi kol ligne |

Ya3ni: les bugs li ta7t bano mn **9raya dyal l-code**. Les prompts QA kay-khlliwk tconfirmihom f l-app khddama.

## 1. Les P0 li kanou f l-md

| # | Sujet | 7ala | Mola7ada |
|---|---|---|---|
| P0-1 | Chauffeur w dispatch | ✅ | Gateway + controller, w kayn test |
| P0-2 | Pointage d'un autre chauffeur | ✅ | |
| P0-3 | Tracking d'autrui | ✅ | Actif f compose ; default `false` ila lancinaha bla compose |
| P0-4 | Expéditions d'autrui (chauffeur) | ✅ | Filtre `driverUserId` (chouf bug B7) |
| P0-5 | COD handover | ⚠️ | `DEPOT_SAFE` ghir, walakin **ma kayt-vérifich `DRIVER:{id}` = chauffeur connecté**. Ma kaynach confirmation par 2ème acteur |
| P0-6 | Annuler mission ≠ annuler commande | ⚠️ | Commande ma kat-annulach, walakin chouf B3 |
| P0-7 | Compte chauffeur lié | ⚠️ | Select zaid, walakin facultatif ("à associer plus tard") |
| P0-8 | Actions facturation | ✅ | Créer / émettre / confirmer (preuve virement obligatoire) |
| P0-9 | ICE / IF / RC | ⚠️ | Zadou, walakin **valeurs fictives par défaut** : prod tqder tkhrrej factures b ICE ghalat |
| P0-10 | Profil prod | ❌ | `SPRING_PROFILES_ACTIVE=prod` ma kaynch f compose wla `.env.prod.example`. Ma kaynach création 1er admin |
| P0-11 | Refresh compte désactivé | ✅ | Access token kayb9a valide ~15 min |
| P0-12 | HTTPS | ❌ | nginx port 80 ghir |

## 2. Bugs li l9it (b l-priorité)

| # | Grav. | Bug | Fin | Correction |
|---|---|---|---|---|
| B1 | P0 | Chauffeur y9der ydir handover b `fromAccount=DRIVER:<autre>` | `CodController.handover` | Comparer m3a l-id dyal chauffeur connecté (nfs l-id li kayt-ktb f `DRIVER:`) |
| B2 | P0 | `usedDrivingMinutesToday` kayt-zad f clock-out w **7ta 7aja ma kat-rj3o l 0** : mn be3d chi ayam chauffeur ghaywelli non éligible (ghir ila l-admin beddel l-qima b yeddih) | `DriverShiftService` | Calculer men les shifts dyal l-youm |
| B3 | P1 | Mn be3d annulation mission d tournée, l'expédition katwelli `AT_HUB` wakha ma wslatch l dépôt. F had l-statut **la client la admin ma y9dro y-annuliwha** | `AssignmentServiceImpl.cancelAssignment`, transitions | `CREATED` ila ma t-scannatch `RECEIVE`, sinon `AT_HUB` |
| B4 | P1 | Ma kaynch bouton "Annuler mission" f l-interface | drivers-page | Zid l'action |
| B5 | P1 | Mobile chauffeur : titre "Mes missions" ghame9 fo9 fond ghame9, **ma kaybanch** (vu f screenshot) | `dashboard.component.html` | `text-white` 3la `h3` d had l-carte |
| B6 | P1 | Client y9der (b API) ybeddel `companyId` dyalo l ay entreprise ; ila beddel email kayfqed l'accès l profil dyalo | `ClientController.update`, `ClientMapper` | Ignorer `companyId`/`email` l CLIENT ; ownership b `userId` |
| B7 | P2 | Mission individuelle (API `POST /api/assignments`, ma kayst3mlhach l-UI) ma kat-7etch `driverUserId` → chauffeur `403`. Annulation dyalha t9der tkhlli statuts incohérents | driver / shipment | Zid `driverUserId` wla 7ayed had l-flow |
| B8 | P1 | Bouton "Simuler paiement (Démo)" bayn l admin 7ta f build prod | `invoice-panel` | Cacher ila `environment.production` |
| B9 | P2 | Chauffeur y9der y9ra ay tournée (`GET /api/route-plans/{id}`) | `RoutePlanController` | Vérifier propriétaire |
| B10 | À décider | Facture auto : `totalTtc = shippingPrice`, walakin à l'émission kayt-zad TVA 20 % fo9 (client kaychouf taman w kaykhlles ×1,2) | billing | 7dded wach l-prix HT wla TTC |

## 3. P1 dyal l-md : chno baqi

**Tdar :** client kay-annuler commande `CREATED` (UI) ; route `work-orders` f gateway ; contrôle conformité ma b9ach kayqbel véhicule ila service down ; client y9der ybeddel profil / yzid adresse (API **bla écran**).

**Mazal :**
- Nom + téléphone destinataire (email facultatif ghir)
- Email / SMS réel dyal statuts (consumer kay-sjjel ghir f la base)
- Lien de suivi automatique l destinataire ; géocodage / geofence automatique
- Mot de passe oublié / changement
- Rate limiting 3la `/api/auth/**` w blacklist "fail-open" : ma t-beddlouch
- Contrôle crédit B2B (`credit-check` ma kay-3yyet lih 7ta 7ed)
- Outbox : 5 essais w `FAILED` définitif ; queue `billing.shipment.review.v1` bla consumer
- Événement véhicule bloqué bla consumer
- Facture auto bla email / ICE → relances ma katmchich
- Téléphone fictif `+212600000000` à l'inscription
- Import CSV bla transaction par ligne
- Gestion des tarifs (écran / API)
- Flyway (ghir client-service), `ddl-auto: update` f lakhrin
- Ordres de travail : écran + clôture
- Paiement en ligne (section 8) : ma bda walou

Tests "accès interdit" kaynin ghir f gateway w `ShipmentController`. Zid tests l COD, clients, chauffeurs.

## 4. Amélioration UI/UX

**Bdaw b hado**
1. Sle7 contraste (B5).
2. 7ayed l-hdra technique li kaychoufha l-utilisateur : "RabbitMQ", "Outbox", "Aucun endpoint COD… backend", "La route tarifaire actuelle…".
3. Formulaire COD : 7ayed saisie manuelle d `ID expédition` / `ID livreur` / `ID marchand` (default = 1, khatar). Recherche b code de suivi w liste chauffeurs.
4. Scan : hub w numéro de tournée yt-3emrou automatiquement mn la mission, machi saisie libre.
5. Page client "Mon profil & adresses".
6. Formulaire expédition en étapes : destinataire → colis → prix → confirmation.

**Mn be3d**
- "Tournées" w "Chauffeurs" jouj pages (daba nefs composant).
- Mobile chauffeur : "ma tournée" b arrêts, bouton appeler, navigation, montant COD kbir.
- Mobile client : KPI f ster wa7d bach la liste tban.
- Login : placeholder neutre (machi `admin@smartlogistics.com`).
- Timeline dyal statut b labels FR (+ AR) f detail expédition.
- États : chargement, vide, erreur b bouton "réessayer" f kol page.

**Clean code**
- `drivers-page` (~1470 lignes TS + ~1390 HTML) w `shipment-list` → composants sghar.
- Java m-ktoub f ster wa7d (`BillingController`, `DailyReportService`) → format.
- README : sle7 la liste des services w 7ayed mots de passe.
