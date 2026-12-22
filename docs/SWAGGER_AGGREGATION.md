# Agrégation Swagger UI / OpenAPI sur l'API Gateway

Ce document décrit la configuration d'agrégation centralisée **Swagger UI** au niveau de `api-gateway` (`http://localhost:8080/swagger-ui.html`) pour l'ensemble des microservices **SmartLogistics**.

## 1. Dépendance Maven (à ajouter dans `api-gateway/pom.xml`)

```xml
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webflux-ui</artifactId>
    <version>2.8.5</version>
</dependency>
```

## 2. Routes de documentation OpenAPI dans `config-repo/api-gateway.yml`

Exposer les schémas `/v3/api-docs` de chaque microservice via Spring Cloud Gateway avec un filtre `RewritePath` :

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: client-service-docs
          uri: lb://client-service
          predicates:
            - Path=/docs/client-service/v3/api-docs
          filters:
            - RewritePath=/docs/client-service/(?<segment>.*), /$\{segment}

        - id: shipment-service-docs
          uri: lb://shipment-service
          predicates:
            - Path=/docs/shipment-service/v3/api-docs
          filters:
            - RewritePath=/docs/shipment-service/(?<segment>.*), /$\{segment}

        - id: vehicle-service-docs
          uri: lb://vehicle-service
          predicates:
            - Path=/docs/vehicle-service/v3/api-docs
          filters:
            - RewritePath=/docs/vehicle-service/(?<segment>.*), /$\{segment}

        - id: driver-service-docs
          uri: lb://driver-service
          predicates:
            - Path=/docs/driver-service/v3/api-docs
          filters:
            - RewritePath=/docs/driver-service/(?<segment>.*), /$\{segment}

        - id: tracking-service-docs
          uri: lb://tracking-service
          predicates:
            - Path=/docs/tracking-service/v3/api-docs
          filters:
            - RewritePath=/docs/tracking-service/(?<segment>.*), /$\{segment}

        - id: billing-service-docs
          uri: lb://billing-service
          predicates:
            - Path=/docs/billing-service/v3/api-docs
          filters:
            - RewritePath=/docs/billing-service/(?<segment>.*), /$\{segment}

springdoc:
  swagger-ui:
    path: /swagger-ui.html
    urls:
      - name: Client Service
        url: /docs/client-service/v3/api-docs
      - name: Shipment Service
        url: /docs/shipment-service/v3/api-docs
      - name: Vehicle Service
        url: /docs/vehicle-service/v3/api-docs
      - name: Driver Service
        url: /docs/driver-service/v3/api-docs
      - name: Tracking Service
        url: /docs/tracking-service/v3/api-docs
      - name: Billing Service
        url: /docs/billing-service/v3/api-docs
```

## 3. URLs d'accès directs par microservice

| Service | Swagger UI direct | OpenAPI JSON |
| :--- | :--- | :--- |
| `client-service` | `http://localhost:8081/swagger-ui.html` | `http://localhost:8081/v3/api-docs` |
| `shipment-service` | `http://localhost:8082/swagger-ui.html` | `http://localhost:8082/v3/api-docs` |
| `vehicle-service` | `http://localhost:8083/swagger-ui.html` | `http://localhost:8083/v3/api-docs` |
| `driver-service` | `http://localhost:8084/swagger-ui.html` | `http://localhost:8084/v3/api-docs` |
| `tracking-service` | `http://localhost:8085/swagger-ui.html` | `http://localhost:8085/v3/api-docs` |
| `billing-service` | `http://localhost:8086/swagger-ui.html` | `http://localhost:8086/v3/api-docs` |

> **Note Sécurité Gateway** : autoriser en lecture publique (`permitAll`) les chemins `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**`, `/webjars/**` et `/docs/**` dans la configuration de sécurité JWT de `api-gateway`.
