# Library Management System

A Java 21 / Spring Boot 4 microservices demo: four business services (Members, Books, Loans, Fines) behind one API gateway, with Eureka discovery and MongoDB.

## Prerequisites

- JDK 21
- Maven
- Docker (Desktop or Engine with Compose); Compose runs MongoDB
- Postman (optional: Newman to run the collection headless)

## Build

```bash
mvn clean verify
```

## Run with Docker Compose

```bash
cp .env.example .env
# edit .env: set DB_PASSWORD, JWT_SECRET (Base64 of a random 32+ byte key), and the admin credentials
docker compose up --build
```

Wait about 30 seconds after startup. The gateway needs this time to fetch the service registry from Eureka.

- Gateway (all API calls): http://localhost:8080
- Swagger UI: http://localhost:8080/swagger-ui.html
- Eureka dashboard: http://localhost:8761

## Services and ports

| Service | Port | Published | URL / purpose |
| --- | --- | --- | --- |
| API Gateway | 8080 | Yes | http://localhost:8080 — all API calls; Swagger UI at http://localhost:8080/swagger-ui.html |
| Discovery Server (Eureka) | 8761 | Yes | http://localhost:8761 — Eureka dashboard |
| Members Service | 8081 | No | Internal; reached through the gateway at `/api/members` and `/api/auth` |
| Books Service | 8082 | No | Internal; reached through the gateway at `/api/books` |
| Loans Service | 8083 | No | Internal; reached through the gateway at `/api/loans` |
| Fines Service | 8084 | No | Internal; reached through the gateway at `/api/fines` |
| MongoDB | 27017 | No | Internal; database for the four business services |

Only ports 8080 and 8761 are published. The four business services are internal and reached through the gateway; MongoDB is internal as well.

Each service has its own Dockerfile (`members-service/Dockerfile`, `books-service/Dockerfile`, `loans-service/Dockerfile`, `fines-service/Dockerfile`, `api-gateway/Dockerfile`, `discovery-server/Dockerfile`); `docker compose up --build` builds them all.

## Log in as the seeded admin

Members-Service creates one admin at startup from `ADMIN_EMAIL`, `ADMIN_PASSWORD`, and `ADMIN_FULL_NAME` in `.env`.

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@library.local","password":"admin12345"}'
```

Send the returned `data.accessToken` as `Authorization: Bearer <token>` on later requests. Tokens expire after 60 minutes; log in again.

## Postman

Import `docs/postman/library.postman_collection.json`. The collection sets `baseUrl` and saves the admin token to `token`. Run in folder order: Auth, Members, Books, Loans, Fines, Negative cases.

## Known limit

There is no distributed transaction across the four services. The Loans-Service orders its calls and compensates (returns the book copy) when a later step fails, which keeps data correct for usual failures. A crash between two steps can still leave the system temporarily inconsistent.
