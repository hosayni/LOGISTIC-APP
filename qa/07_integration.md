# Rapport QA — Intégrations Inter-Services, RabbitMQ & Kafka (`qa/07_integration.md`)

Date : 2026-12-29  
Commit de référence : `9721a90` (local, non poussé)

## 1. Appels synchrones REST / Feign / RestClient

| Source | Cible | Endpoint | Protection / Statut |
|---|---|---|---|
| `api-gateway` | `client-service` | `GET /api/clients/internal/user/{id}` | `WebClient` (timeout 4s), interne uniquement — `PASS` (testé dans Gateway) |
| `api-gateway` | `client-service` | `POST /api/users/authenticate` | `WebClient`, interne uniquement — `PASS` (`AuthControllerTest`) |
| `shipment-service` | `client-service` | `GET /api/clients/{id}` | OpenFeign + Resilience4j — `PASS` (`ClientIntegrationServiceTest`, 2/2) |
| `driver-service` | `shipment-service` | `GET /api/shipments/{id}`, `POST /internal/manifest`, `POST /internal/rescue`, `POST /internal/{id}/release-assignment`, `GET /internal/{id}/recipient` | OpenFeign + Resilience4j — `PASS` (`FeignPatchTransportTest`, `AssignmentServiceImplTest`) |
| `driver-service` | `vehicle-service` | `GET /api/vehicles/{id}`, `PATCH /api/vehicles/{id}/status` | OpenFeign + Resilience4j — `PASS` (`VehicleIntegrationServiceFallbackTest`, 4/4) |
| `driver-service` | `billing-service` | `POST /api/billing/cod/internal/receipt` | Feign — `PASS` (vérifié via mock dans `AssignmentServiceImplTest`) |
| `billing-service` | `driver-service` | `GET /api/drivers/internal/by-user/{userId}` | `RestClient` (`DriverIdentityClient`, `billing.driver-lookup.enabled`) — `PASS` (`CodControllerTest`) |
| `billing-service` | `shipment-service` | `GET /api/shipments/{id}` | `RestClient` (`ShipmentInfoClient`, `billing.shipment-lookup.enabled`) — `PASS` (`PaymentServiceTest`) |

## 2. Bus RabbitMQ (`logistics.notifications.exchange` — topic)

| Routing key | Producteur | Queue / Consommateur | Statut |
|---|---|---|---|
| `notification.shipment.created` | `shipment-service` (`OutboxRelayScheduler`) | `notifications.shipment.created.queue` (`shipment-service`) + binding `tracking-service` (`ShipmentNotificationListener`) | `PASS` (contrat vérifié) |
| `notification.shipment.status.changed` | `shipment-service` (`OutboxRelayScheduler`) | `notifications.shipment.status.queue` (`shipment-service`) + binding `tracking-service` | `PASS` (contrat vérifié) |
| `notification.shipment.delivered` | `shipment-service` (`OutboxRelayScheduler`) | `notifications.shipment.delivered.queue` + `billing.shipment.delivered.v1` (`ShipmentDeliveredBillingListener`) | `PASS` (`ShipmentDeliveredBillingListenerTest`, 3/3) |
| `notification.shipment.delayed` | `shipment-service` (`OutboxRelayScheduler`) | `notifications.shipment.delayed.queue` (`shipment-service`) | `PASS` (contrat vérifié) |
| `payment.confirmed` | `billing-service` (`PaymentService`) | `shipment.payment.confirmed.v1` (`PaymentConfirmedListener`) | `PASS` (`PaymentServiceTest` + `PaymentConfirmedListenerTest`) |
| `notification.shipment.delivered` (DLX) | `logistics.notifications.dlx` | `billing.shipment.review.v1` | **ORPHELINE** — aucun `@RabbitListener` dans le dépôt (recommandation P2 : ajouter un consommateur d'alerte/rejeu ou supervision DLQ) |

## 3. Bus Kafka

| Topic | Producteur | Consommateur | Statut |
|---|---|---|---|
| `tracking.vehicle.telemetry.v1` | `tracking-service` (`TelemetryService`) | `tracking-service` (`groupId=tracking-telemetry-v1`) | `PASS` (`TrackingBackendIntegrationTest`, `TrackingTopologyTest`) |
| `tracking-delayed-summaries` | `tracking-service` (Kafka Streams) | `tracking-service` (`DelayDetectionService`) | `PASS` (`TrackingTopologyTest`, 7/7) |
| `vehicle.compliance.blocked.v1` | `vehicle-service` (`KafkaComplianceEventPublisher`) | **Aucun consommateur dans le dépôt** | **ORPHELIN** (recommandation P2 : consommer côté `driver-service` ou notifications) |
| `tracking.geofence.entered.v1` / `tracking.geofence.exited.v1` | `tracking-service` (`GeofenceService`) | **Aucun consommateur dans le dépôt** | **ORPHELIN** (recommandation P2 : brancher sur notifications client/exploitation) |

## 4. Tests live inter-conteneurs
- **Docker Compose YAML (`dev` + `prod`)** : `PASS` (`COMPOSE_VALID`).
- **Trafic réel RabbitMQ / Kafka / PostgreSQL / Redis / MinIO** : **`BLOCKED`** en local (démon Docker absent : `unix:///var/run/docker.sock`).

## Bilan `qa/07_integration.md`
- **PASS** : 15 contrats REST/messaging validés par tests unitaires/intégration embarqués
- **Orphelins signalés (améliorations P2, non bloquants)** : `billing.shipment.review.v1`, `vehicle.compliance.blocked.v1`, `tracking.geofence.entered.v1`, `tracking.geofence.exited.v1`
- **BLOCKED** : tests runtime live sur stack Docker complète
