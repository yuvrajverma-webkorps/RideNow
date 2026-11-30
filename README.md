# RideNow

RideNow is a learning project for booking rides. A passenger requests a trip, the app looks for an approved driver
nearby, and both people can follow the trip as it changes.

This project is still a demo. It does not take payments and is not ready to run a real taxi service.

## What is in the project?

```mermaid
flowchart LR
    Person[Passenger, driver, or admin] --> Site[Web pages]
    Site -->|Requests| API[Java backend]
    API --> DB[(MySQL: saved accounts and rides)]
    API --> Cache[(Redis: recent driver locations)]
    API -->|Live updates| Site
```

- **Website:** separate pages for passengers, drivers, and admins.
- **Backend:** checks requests, applies ride rules, and sends updates.
- **MySQL:** keeps accounts, rides, driver details, and ride history.
- **Redis:** temporarily keeps recent driver locations to help find nearby drivers.

## Start the app

The easiest way is with Docker Desktop. Open PowerShell in this folder and run:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Open `.env` and set values for `MYSQL_ROOT_PASSWORD`, `MYSQL_PASSWORD`, and `JWT_SECRET`. These are local development
settings. Keep `.env` private.

Then start RideNow:

```powershell
docker compose up --build
```

Open the site at <http://localhost:3000>. The API health check is <http://localhost:8083/actuator/health>.

To stop the app, press `Ctrl+C` or run `docker compose down`. That keeps your saved database. `docker compose down -v`
deletes saved database and Redis data.

## Read the other guides

- [Run it on your computer](docs/LOCAL_DEVELOPMENT.md): startup steps and common problems.
- [Run it with Docker](docs/DOCKER_SETUP.md): what Docker starts and useful commands.
- [Try it on an AWS EC2 server](docs/EC2_DEPLOYMENT.md): beginner steps for a demo server.
- [Run the Jenkins pipeline](docs/JENKINS_SETUP.md): configure tests, image publishing, and optional deployment.
- [Website guide](frontend/README.md): pages, maps, and how the website talks to the backend.
- [Backend guide](docs/backend/README.md): database, ride rules, API routes, and Java code layout.

## What passengers, drivers, and admins can do

- **Passenger:** create an account, choose pickup and destination, see an estimated fare, request a ride, and follow
  trip updates.
- **Driver:** apply with vehicle details, wait for admin approval, go online, receive ride offers, and update trip
  progress.
- **Admin:** review driver applications and view user and ride lists.

The app uses a map from OpenStreetMap and demo services for address search and road routes. These are useful for
learning, but they do not promise reliable service for a public business. Payments and production mapping are not
included.

## Run the Java tests

With Maven installed, run:

```powershell
mvn test
```

Or use Docker Desktop if Maven is not installed:

```powershell
docker run --rm -v "${PWD}:/workspace" -w /workspace maven:3.10.2-eclipse-temurin-21-alpine mvn test
```

The tests check Java rules and send sample HTTP requests to the API. They use fake database and Redis services, so they
do not test a complete live ride against real services.
