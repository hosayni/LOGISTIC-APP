# SmartLogistics - M5 Tracking Service

## Author

Douae Zouizine - EMSI Tanger
Software Engineering - 5DDSIT

## Overview

Tracking Service is a microservice responsible for shipment
tracking, event history, real-time stream processing and
automatic delay detection.

## Technologies

- Java 17
- Spring Boot 3.4.12
- Spring Cloud 2024.0.3
- Spring Data JPA
- PostgreSQL
- Apache Kafka
- Kafka Streams
- Eureka Discovery
- API Gateway
- JWT Authentication
- Angular
- Docker Compose
- JUnit 5 and Mockito

## Features

- Creation of shipment tracking events
- Search by shipment ID or tracking code
- Chronological shipment history
- Latest shipment status and location
- Estimated delivery date tracking
- Kafka Streams aggregation using KTable
- Automatic delay detection
- Duplicate delay alert prevention
- Automatic alert resolution after delivery or cancellation
- JWT authentication and role-based authorization
- Angular graphical tracking timeline
- Administrator delay alert dashboard

## Architecture

Angular (4200)
    |
API Gateway (8080)
    |
Tracking Service (8085)
    |
PostgreSQL (5436) / Kafka (9092)

Eureka Discovery: 8761

## Kafka Topics

| Topic | Description |
| --- | --- |
| tracking-events | Shipment tracking events |
| tracking-aggregated | Aggregated shipment state |
| tracking-delayed-summaries | Internal delay detection results |
| delay-alerts | Registered delay alerts |

Delay detection is based on the estimated delivery date
or a shipment remaining in the same stage for over 24 hours.

## REST API

Base URL: http://localhost:8080/api/tracking

| Method | Endpoint | Description |
| --- | --- | --- |
| POST | /events | Create tracking event |
| GET | /shipment/{shipmentId} | Shipment history |
| GET | /shipment/{shipmentId}/summary | Shipment summary |
| GET | /code/{trackingCode} | History by tracking code |
| GET | /code/{trackingCode}/summary | Summary by tracking code |
| GET | /delays | Active delay alerts |

## Security

All tracking API requests require a valid JWT.

| Operation | ADMIN | CLIENT | DRIVER |
| --- | --- | --- | --- |
| Read tracking history | Yes | Yes | Yes |
| Read tracking summary | Yes | Yes | Yes |
| Create tracking event | Yes | No | Yes |
| Read global delay alerts | Yes | No | No |

The JWT_SECRET environment variable must match the
API Gateway signing secret.

Do not commit production credentials or JWT secrets.

## Local Installation

### Infrastructure

From the repository root:

    docker compose -f docker-compose.tracking.yml up -d

### Discovery Server

    cd discovery-server
    mvn spring-boot:run

### API Gateway

    cd api-gateway
    mvn spring-boot:run

### Tracking Service

Configure JWT_SECRET with the same secret as the gateway.

For local Windows development using PowerShell:

    $env:EUREKA_ENABLED = "true"
    $env:EUREKA_URI = "http://localhost:8761/eureka/"
    $env:EUREKA_INSTANCE_PREFER_IP_ADDRESS = "true"
    $env:EUREKA_INSTANCE_IP_ADDRESS = "127.0.0.1"

    cd tracking-service
    mvn spring-boot:run

### Angular Frontend

    cd frontend-angular
    npm install
    npx ng serve --port 4200

Application: http://localhost:4200

Swagger: http://localhost:8085/swagger-ui.html

## Automated Tests

Run:

    mvn test

Validated results:

| Test class | Passed |
| --- | --- |
| TrackingServiceTest | 4 |
| JwtServiceTest | 5 |
| TrackingTopologyTest | 5 |
| Total | 14 |

Failures: 0
Errors: 0
Skipped: 0

Manual HTTP tests also validated authentication,
role restrictions and API Gateway integration.

## Integration and Limitations

- Shipment ownership and driver assignment authorization
  require integration with the corresponding microservices.
- RabbitMQ notification delivery requires integration
  with the notification module.
- The 24-hour stage duration threshold requires team approval.
- Local Docker and Eureka settings must be adapted for deployment.
- Reliable event publication and concurrent event processing
  require further production hardening.
- Demo shipment records are intended for local testing.

## Git Branch

feature/tracking-service

SmartLogistics - EMSI Academic Project 2026/2027
