# RideNow

RideNow is a ride-booking application with a Java/Spring Boot modular-monolith backend and a responsive multi-page browser frontend. Separate passenger, driver, and admin pages use the current role-protected APIs for booking, driver offers and trip progress, and operations review.

## Read the complete guides

- [Local development setup: prerequisites, native backend workflow, service startup, ports, and troubleshooting](docs/LOCAL_DEVELOPMENT.md)
- [Docker setup: prerequisites, environment configuration, containers, volumes, commands, and troubleshooting](docs/DOCKER_SETUP.md)
- [AWS EC2 deployment: create a server, install Docker, start RideNow, and open the demo](docs/EC2_DEPLOYMENT.md)
- [Backend README: architecture, all entities and DTOs, every REST route, business rules, security, migrations, methods, events and configuration](docs/backend/README.md)
- [Frontend README: screens, files, client state, calculations, API calls, user flows and limitations](frontend/README.md)

These guides describe the code as it currently exists. They distinguish implemented behavior from planned or illustrative behavior.

## Architecture at a glance

```mermaid
flowchart LR
  Browser[RideNow web UI\nNginx :3000] -->|/api/v1| API[Spring Boot API :8082]
  Browser <-->|/ws STOMP| API
  API --> MySQL[(MySQL 8.4\nFlyway migrations)]
  API --> Redis[(Redis 7\nDriver GEO + freshness)]
  API --> User[Identity + JWT]
  API --> Ride[Booking + lifecycle]
  API --> Match[Matching + offers]
  API --> Location[Driver location]
  API --> Notify[WebSocket events]
  Match --> MySQL
  Match --> Redis
  Location --> Redis
  Ride -. status after commit .-> Notify
```

## Run locally

Prerequisite: Docker Desktop with Compose. From this directory:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
# Set local-only values for MYSQL_ROOT_PASSWORD, MYSQL_PASSWORD and JWT_SECRET.
docker compose up --build
```

Open the frontend at `http://localhost:3000`. The API is available directly at `http://localhost:8083`; its health endpoint is `http://localhost:8083/actuator/health`.

The sample `.env.example` is for local development only. `.env` is ignored by Git. Keep production credentials out of source control. Optional admin bootstrap requires both `ADMIN_BOOTSTRAP_EMAIL` and `ADMIN_BOOTSTRAP_PASSWORD`; the password must be at least 12 characters.

Stop containers with `docker compose down`. This preserves named database/cache volumes. Removing volumes deletes local database/cache data.

## What the application does

```mermaid
sequenceDiagram
  actor P as Passenger
  participant UI as Browser UI
  participant API as RideNow API
  participant DB as MySQL
  participant R as Redis GEO
  actor D as Driver

  P->>UI: choose pickup, destination and category
  UI->>API: POST /fares/estimate
  API-->>UI: estimated fare by vehicle class
  P->>UI: request ride
  UI->>API: POST /rides + Idempotency-Key
  API->>DB: save ride + REQUESTED history
  API-->>UI: rideId
  UI->>API: POST /matching/rides/{rideId}/offers
  API->>R: search nearby fresh driver coordinates
  API->>DB: filter approved/available; reserve nearest
  API->>DB: create five-minute offer + assign ride
  D->>API: accept or reject offer
  API->>DB: update offer, ride and status history
  API-->>UI: status via WebSocket and REST polling
  D->>API: update location / progress ride
  API->>R: refresh driver coordinate and timestamp
  API-->>P: private ride status/location updates
```

The passenger page uses a global OpenStreetMap tile map, address search, and a demo OSRM driving route. These external map services are for development/demo use and do not provide production guarantees. Fare estimates are calculated by the backend from the selected route distance and time. See [frontend map notes](frontend/README.md#interactive-map-and-route).

## Technology and service layout

- Backend: Java 21, Spring Boot 3.5, Spring MVC, Security, JPA, validation, Actuator, WebSocket/STOMP.
- Persistence: MySQL 8.4, schema managed by Flyway V1-V11.
- Temporary location index: Redis 7 GEO and two-minute freshness timestamps.
- Frontend: separate passenger, driver, admin, and landing pages using plain HTML/CSS/JavaScript, served by Nginx; no Node or npm step.
- Local ports: frontend 3000, API 8083, MySQL 3308, Redis 6379 (configurable through `.env`).

The current application is a modular monolith. PostgreSQL, Kafka, payment processing, cloud deployment, CI/CD, and mobile apps remain future work.

## Main user journeys

- Passenger: register/sign in -> set locations -> see fare estimate -> create ride -> dispatch to nearby approved driver -> track status/location -> cancel if still allowed -> view history.
- Driver: apply with account/license/vehicle -> admin review -> sign in -> go online -> share location -> accept/decline offers -> mark arriving -> start -> complete or cancel before trip starts.
- Admin: bootstrap first admin through environment -> sign in -> review pending drivers -> inspect paginated user/ride summaries.

## Verification performed

The Java unit suite now covers core fare, account, driver approval/availability, ride lifecycle and idempotency, matching, live location, JWT/WebSocket authorization, request validation, scheduling/events, and selected controller contracts. Run it with `mvn test`, or use Docker if Maven is not installed:

```powershell
docker run --rm -v "${PWD}:/workspace" -w /workspace maven:3.10.2-eclipse-temurin-21-alpine mvn test
```

These are unit tests with mocked repositories/cache; they do not replace end-to-end tests against MySQL, Redis, or a real browser.
