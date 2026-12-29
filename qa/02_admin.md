# Rapport QA — Parcours Administrateur (`qa/02_admin.md`)

Date : 2026-12-29  
Commit de référence : `9721a90` (local, non poussé)  
Périmètre : tests unitaires/contrôleurs/filtre exécutés + compilation Angular + validation Compose. Les scénarios live multi-conteneurs sont marqués `BLOCKED` (démon Docker local absent : `unix:///var/run/docker.sock`).

## Résultats par fonctionnalité

| ID | Scénario ADMIN | Statut | Preuve / Détail |
|---|---|---|---|
| ADM-01 | Gestion des comptes utilisateurs (`/api/users/**`, activation/désactivation) | `PASS` | `UserAccountServiceImplTest` (11/11) + `JwtAuthenticationGatewayFilterTest` (13/13 : ADMIN autorisé, CLIENT/DRIVER 403). |
| ADM-02 | Création initiale Admin en production (`@Profile("prod")`) | `PASS` | `ProdAdminBootstrapTest` (3/3 : ignore si ADMIN présent, échoue si env vars absentes, crée depuis `BOOTSTRAP_ADMIN_*`). |
| ADM-03 | Gestion clients & comptes B2B (ICE 15 chiffres, plafond de crédit, Envers) | `PASS` | `ClientServiceImplTest` (13/13), `CompanyAccountServiceImplTest` (11/11), `PhoneNormalizationServiceTest` (13/13), `AddressValidationServiceTest` (4/4). |
| ADM-04 | Parc véhicules, conformité documentaire & maintenance préventive | `PASS` | `VehicleServiceImplTest` (6/6), `VehicleDocumentServiceImplTest` (6/6), `VehicleSmartUnlockTest` (6/6), `PreventiveMaintenanceServiceImplTest` (5/5), `VehicleAnalyticsServiceImplTest` (3/3). |
| ADM-05 | Création chauffeur avec compte `userId` obligatoire (P0-7) | `PASS` | `drivers-page.component.ts/.html` (`Validators.required` en création, optionnel en édition), build Angular prod vert. |
| ADM-06 | Affectation / Tournées (`DispatchService`) — blocage `PREPAID` non payé | `PASS` | `DispatchServiceTest` (2/2 : capacité cumulée + rejet `PREPAID` `UNPAID`). `ParcelOperationsTest` (5/5). |
| ADM-07 | Annulation mission par ADMIN (B3 & B4) | `PASS` | `ParcelOperationsTest.releaseAssignmentReturnsCreatedWhenUnscannedAndAtHubWhenScanned` + `AssignmentServiceImplTest.cancelAssignment` + bouton « Annuler la mission » (`ConfirmDialogService`). |
| ADM-08 | Optimisation VRP & accès plans de tournée | `PASS` | `RouteOptimizationServiceTest` (2/2), `RoutePlanControllerTest` (2/2 : ADMIN accède à tout plan). |
| ADM-09 | Émission factures fiscales PDF + validation fail-fast prod (P0-9) | `PASS` | `InvoiceLegalDocumentTest` (3/3), `SellerFiscalConfigValidatorTest` (3/3 : fail-fast si `BILLING_SELLER_ICE` ≠ 15 chiffres ou IF/RC vide). |
| ADM-10 | Panneau COD avec sélecteurs réels (expéditions COD, chauffeurs, clients) | `PASS` | `cod-panel.component.ts` + build Angular prod vert + zéro jargon technique. |
| ADM-11 | Historique des paiements simulés & remboursement ADMIN | `PASS` | `PaymentServiceTest.refundIsAdminOnlyAndPublishesRefundedStatus`, `PaymentControllerTest`, `payments-panel.component.ts` + `ConfirmDialogService`. |
| ADM-12 | Ancien test webhook sandbox masqué en production (B8) | `PASS` | `invoice-panel.component.ts` et `reports-panel.component.ts` conditionnés à `!environment.production`; `SandboxPaymentController` sous `@Profile("!prod")`. |
| ADM-13 | Parcours navigateur live sur stack Docker complète (login, CRUD, PDF MinIO) | `BLOCKED` | `docker info` échoue : `unix:///var/run/docker.sock: connect: no such file or directory`. |

## Bilan `qa/02_admin.md`
- **PASS** : 12
- **FAIL** : 0
- **BLOCKED** : 1 (test navigateur live multi-conteneurs)
