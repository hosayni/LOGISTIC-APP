# Rapport QA — Parcours Chauffeur (`qa/04_driver.md`)

Date : 2026-12-29  
Commit de référence : `9721a90` (local, non poussé)

## Résultats par fonctionnalité

| ID | Scénario DRIVER | Statut | Preuve / Détail |
|---|---|---|---|
| DRV-01 | Tableau de bord chauffeur & contraste carte « Mes missions » (B5) | `PASS` | `dashboard.component.html` (`[class.text-white]="link.route === '/drivers'"`), `app.component.spec.ts` (3/3). |
| DRV-02 | Séparation missions actives / historique + rafraîchissement | `PASS` | `drivers-page.component.spec.ts` (1/1). |
| DRV-03 | Clock-in, changement statut (`DRIVING`/`BREAK`), clock-out & reset HOS journalier (B2) | `PASS` | `DriverShiftServiceTest` (6/6 : reset à `0` sur fuseau `Africa/Casablanca` si seuls des shifts d'hier existent, somme exacte sur shifts du jour). |
| DRV-04 | Scan colis (`HUB_RECEIVE`, pré-remplissage `hub`/`route`, bannière HTTP) | `PASS` | `scan.component.spec.ts` (1/1), `scan.component.ts/.html` (`!isSecureContext` affiche l'avis HTTP douchette/saisie manuelle). |
| DRV-05 | Preuve de livraison ePOD : repli mobile/HTTP `<input type="file" capture="environment">` | `PASS` | `drivers-page.component.html` (`onPodFileSelected`, avis `!isSecureContext`), `AssignmentServiceImplTest.uploadDeliveryProof_*`. |
| DRV-06 | Livraison `COD` déjà payée en ligne : badge « Déjà payé en ligne — ne rien encaisser » | `PASS` | `AssignmentServiceImplTest.onlinePaidCodCompletesWithoutCashCollectionOrDriverBillingConfirm` (aucun appel `billing.confirm`), badge présent dans `drivers-page.component.html` et `mission-shipment.component.ts`. |
| DRV-07 | Livraison `COD` non payée : montant exact obligatoire | `PASS` | `AssignmentServiceImplTest.codRequiresExactReceiptEvenWithProof`. |
| DRV-08 | Remise de caisse COD strictement limitée au compte `DRIVER:<ownId> -> DEPOT_SAFE` (B1) | `PASS` | `CodControllerTest` (4/4 : autre chauffeur 403, header `X-User-Id` absent 403, destination autre que `DEPOT_SAFE` 403, propre compte autorisé). |
| DRV-09 | Accès au plan de tournée limité au chauffeur affecté (B9) | `PASS` | `RoutePlanControllerTest` (2/2 : autre chauffeur 403, propre plan 200). |
| DRV-10 | Lecture seule `GET /api/billing/payments/shipment/{id}` (POST paiement refusé) | `PASS` | `JwtAuthenticationGatewayFilterTest.simulatedPaymentRoutesEnforcePublicBypassRefundAdminOnlyAndDriverReadOnly`. |
| DRV-11 | Test caméra/GPS réel sur smartphone en HTTP (`http://<IP>`) | `BLOCKED` | Nécessite appareil mobile + serveur HTTP déployé (contraintes documentées dans `docs/DEPLOYMENT_GUIDE.md` et replis codés). |

## Bilan `qa/04_driver.md`
- **PASS** : 10
- **FAIL** : 0
- **BLOCKED** : 1 (test matériel réel mobile sur HTTP)
