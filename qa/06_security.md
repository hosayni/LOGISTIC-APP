# Rapport QA — Sécurité & Matrice RBAC (`qa/06_security.md`)

Date : 2026-12-29  
Commit de référence : `9721a90` (local, non poussé)

## Matrice Endpoint × Rôle (API Gateway + Contrôleurs)

| Endpoint | Public (sans JWT) | CLIENT | DRIVER | ADMIN | Preuve |
|---|---|---|---|---|---|
| `POST /api/auth/login`, `/register`, `/refresh`, `/logout` | Autorisé (rate-limité IP) | Autorisé | Autorisé | Autorisé | `AuthControllerTest` (6/6), `RateLimiterConfigTest` (4/4) |
| `GET /api/tracking/public/**` | Autorisé (headers purgés) | Autorisé | Autorisé | Autorisé | `JwtAuthenticationGatewayFilterTest` |
| `GET/POST /api/billing/public/pay/{token}/**` | Autorisé (headers purgés) | Autorisé | Autorisé | Autorisé | `JwtAuthenticationGatewayFilterTest`, `PaymentControllerTest` |
| `/api/users/authenticate` | `403` | `403` | `403` | `403` (interne uniquement) | `JwtAuthenticationGatewayFilterTest` |
| `/api/drivers/internal/**`, `/api/clients/internal/**`, `/api/shipments/internal/**`, `/api/billing/internal/**`, `/api/billing/cod/internal/**` | `403` | `403` | `403` | `403` (interne uniquement) | `JwtAuthenticationGatewayFilterTest` |
| `GET/POST/PUT/PATCH /api/users/**` | `401` | `403` | `403` | Autorisé | `JwtAuthenticationGatewayFilterTest` |
| `PUT /api/clients/{id}` | `401` | Propre profil uniquement (`email` & `companyId` verrouillés) | `403` | Autorisé | `ClientControllerTest` (2/2) |
| `POST/DELETE /api/clients` | `401` | `403` | `403` | Autorisé | `JwtAuthenticationGatewayFilterTest` |
| `PUT /api/shipments/{id}/cancel` | `401` | Propre expédition (`X-Client-Id`) | `403` | Autorisé | `JwtAuthenticationGatewayFilterTest` |
| `POST /api/billing/payments` | `401` | Propre expédition/facture | `403` | Autorisé | `JwtAuthenticationGatewayFilterTest`, `PaymentServiceTest` |
| `GET /api/billing/payments/shipment/{id}` | `401` | Propre expédition | Lecture seule | Autorisé | `JwtAuthenticationGatewayFilterTest` |
| `POST /api/billing/payments/{id}/refund` | `401` | `403` | `403` | Autorisé | `JwtAuthenticationGatewayFilterTest`, `PaymentServiceTest` |
| `POST /api/billing/cod/handover` | `401` | `403` | Uniquement `DRIVER:<ownId> → DEPOT_SAFE` | Autorisé | `CodControllerTest` (4/4) |
| `POST /api/route-plans/dispatch`, `/optimize`, `/{id}/rescue` | `401` | `403` | `403` | Autorisé | `JwtAuthenticationGatewayFilterTest` |
| `GET /api/route-plans/{planId}` | `401` | `403` | Propre tournée uniquement | Autorisé | `RoutePlanControllerTest` (2/2) |
| `POST /api/vehicles`, `PATCH /api/vehicles/{id}/status` | `401` | `403` | `403` (inspections POST uniquement) | Autorisé | `JwtAuthenticationGatewayFilterTest` |
| `POST /api/billing/webhooks/sandbox-payment` | Désactivé en `prod` (`@Profile("!prod")`) | Désactivé en `prod` | Désactivé en `prod` | Désactivé en `prod` | `SandboxPaymentController` |

## Points de vigilance sécurité (connus / hors scope)
1. **HTTP sans TLS sur IP (Décision 1)** : identifiants, JWT, liens publics et données personnelles circulent en clair. Risque accepté temporairement et documenté dans `docs/DEPLOYMENT_GUIDE.md`.
2. **En-têtes internes entre microservices** : protégés côté externe par `isInternalOnlyPath` sur la Gateway, mais pas encore par mTLS/clé inter-services si un conteneur du réseau Docker est compromis (recommandation future P2).
3. **Mode `PAYMENT_SIMULATION_ENABLED=true` en prod (Décision 2)** : aucune donnée de carte bancaire ni transaction réelle ; tous les reçus portent la mention explicite « MODE SIMULATION ».
4. **Tests de pénétration live sur conteneurs** : `BLOCKED` (Docker daemon local absent).

## Bilan `qa/06_security.md`
- **PASS** : 17 règles vérifiées par tests automatisés
- **FAIL** : 0
- **BLOCKED** : 1 (scan dynamique / tests curl live sur stack Docker)
