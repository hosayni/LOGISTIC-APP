# Rapport QA — Parcours Client (`qa/03_client.md`)

Date : 2026-12-29  
Commit de référence : `9721a90` (local, non poussé)

## Résultats par fonctionnalité

| ID | Scénario CLIENT | Statut | Preuve / Détail |
|---|---|---|---|
| CLI-01 | Page self-service `/profile` (nom, téléphone, préférences, carnet d'adresses) | `PASS` | `client-profile.component.ts`, route `/profile` (`roleGuard(['CLIENT'])`), entrée sidebar « Mon profil » réservée à `CLIENT`, build Angular prod vert. |
| CLI-02 | Immutabilité de `email` et `companyId` lors de `PUT /api/clients/{id}` (B6) | `PASS` | `ClientControllerTest.clientUpdateShouldPreserveEmailAndCompanyId` (2/2). |
| CLI-03 | Isolation inter-clients sur lecture/modification profil & adresses | `PASS` | `ClientControllerTest.clientCannotUpdateAnotherClientsProfileBySpoofingEmail` (403 même en usurpant l'email via `X-User-Id`). |
| CLI-04 | Création expédition, calcul tarif/poids volumétrique, étiquettes PDF/ZPL | `PASS` | `ShipmentServiceImplTest` (17/17), `VolumetricWeightServiceTest` (3/3), `LabelGenerationServiceTest` (5/5), `ShipmentControllerWebMvcTest` (8/8). |
| CLI-05 | Annulation de sa propre expédition (`CREATED`) via la Gateway | `PASS` | `JwtAuthenticationGatewayFilterTest.clientShouldCancelOwnShipmentAndManageOwnAddressesWhileDriverCannotCancel`. |
| CLI-06 | Suivi public par jeton (`GET /api/tracking/public/**`) sans JWT | `PASS` | `JwtAuthenticationGatewayFilterTest.publicTrackingRouteShouldBeAccessibleWithoutJwt`, `TrackingV2Test` (5/5). |
| CLI-07 | Paiement simulé `PREPAID` (montant calculé côté serveur, idempotent, reçu) | `PASS` | `PaymentServiceTest.initiateUsesServerComputedAmountAndIsIdempotent`, `PaymentSimulationComponent` (`/billing/pay/:id`), zéro champ carte bancaire, bandeau « MODE SIMULATION — aucun argent réel ». |
| CLI-08 | Génération lien public `COD` destinataire + repli modale sur HTTP | `PASS` | `PaymentServiceTest.simulateCodSuccessRecordsOnlineCustodyAndPublishesEvent`, `shipment-list.component.ts/.html` (`codLinkModal` si presse-papiers bloqué sur HTTP). |
| CLI-09 | Copie/téléchargement ZPL en HTTP sans presse-papiers | `PASS` | `shipment-list.component.ts` : vérifie `!navigator.clipboard?.writeText` puis déclenche le téléchargement `label-<code>.zpl`. |
| CLI-10 | Remboursement interdit au CLIENT (ADMIN uniquement) | `PASS` | `PaymentServiceTest.refundIsAdminOnlyAndPublishesRefundedStatus` (403) + `JwtAuthenticationGatewayFilterTest` (403). |
| CLI-11 | Parcours client live dans un navigateur contre la stack Docker | `BLOCKED` | Démon Docker local absent (`unix:///var/run/docker.sock`). |

## Bilan `qa/03_client.md`
- **PASS** : 10
- **FAIL** : 0
- **BLOCKED** : 1 (navigation live multi-conteneurs)
