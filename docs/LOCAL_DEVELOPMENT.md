# Run RideNow on Your Computer

This guide shows how to start RideNow on your own computer. The easiest way is Docker Compose. A second option is to run
the Java backend directly while developing it.

For Docker details, see [Docker Setup](DOCKER_SETUP.md). For running the app on AWS,
see [EC2 Deployment](EC2_DEPLOYMENT.md).

## What starts

```mermaid
flowchart LR
    Browser[Browser :3000] --> Web[Nginx frontend]
    Web -->|/api and /ws| API[Spring Boot API]
    API --> MySQL[(MySQL)]
    API --> Redis[(Redis)]
```

The WebSocket connection is part of the API. It does not need a separate program or command.

## Option 1: Start everything with Docker

You need Docker Desktop and a web browser. You do not need to install Java, Maven, MySQL, Redis, or Node.js.

Open PowerShell in the project folder. For this copy of the project, that is:

```powershell
cd C:\Users\USER\Downloads\RideNow\ridenow
```

If you do not already have a `.env` file, create one from the example:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Start the application:

```powershell
docker compose up --build
```

Wait for the services to start, then open:

- RideNow: <http://localhost:3000>
- API check: <http://localhost:8083/actuator/health>

The browser asks for location only after someone chooses **Use my location**, **Go online**, or another location button. Opening RideNow on this same computer at `localhost` allows the browser prompt. If you open it from a phone or another computer using `http://<computer-ip>:3000`, browsers block location access because that address is not HTTPS. To use location from other devices, serve RideNow from an HTTPS address with a certificate trusted by those devices. The app cannot grant this permission on the user's behalf.

The example `.env` values are only for your own computer. Do not use them on a public server. Keep `.env` private and do
not upload it to GitHub.

### Common commands

```powershell
# Start in the background
docker compose up --build -d

# See whether each part is running
docker compose ps

# View messages from all parts
docker compose logs -f

# View messages from only the API
docker compose logs -f api

# Stop RideNow but keep your database
docker compose down
```

Your database is kept when you stop the app. To delete all saved local database and Redis data, run
`docker compose down -v`. This cannot be undone.

## Option 2: Run the Java backend directly

Use this option when you are working on the Java backend. You need Java 21 and Maven 3.9 or newer. You can still use
Docker for MySQL and Redis.

First start the database and Redis:

```powershell
docker compose up -d mysql redis
```

Set the connection details for the Java program in the same PowerShell window. These sample values match `.env.example`:

```powershell
$env:SERVER_PORT = "8082"
$env:DB_URL = "jdbc:mysql://localhost:3308/ridenow_db"
$env:DB_USERNAME = "ridenow_user"
$env:DB_PASSWORD = "ridenow_password"
$env:REDIS_HOST = "localhost"
$env:REDIS_PORT = "6379"
$env:JWT_SECRET = "cmlkZW5vdy1sb2NhbC1kZXYtb25seS1qd3Qtc2VjcmV0LWtleS0zMi1ieXRlcw=="
mvn spring-boot:run
```

The API is now at <http://localhost:8082>. Press `Ctrl+C` to stop it. The database and Redis containers can be stopped
with `docker compose down`.

The frontend is set up to run behind the Nginx proxy in Docker Compose. If you run the API directly, the frontend needs
a local web proxy that sends `/api/` and `/ws` requests to the API. Opening `frontend/index.html` directly or using a
basic file server will not connect the frontend to the API.

For macOS or Linux, use `export NAME=value` instead of `$env:NAME = "value"`.

## Where each part listens

| Part                    | Address on your computer |
|-------------------------|--------------------------|
| Frontend                | `http://localhost:3000`  |
| API in Docker           | `http://localhost:8083`  |
| API when run with Maven | `http://localhost:8082`  |
| MySQL                   | `localhost:3308`         |
| Redis                   | `localhost:6379`         |

## If something does not start

- If Docker says `MYSQL_PASSWORD` or `JWT_SECRET` is missing, check that `.env` exists in the project folder.
- If a port is busy, stop the other app using it or change the port in `.env`.
- If the API stops, read its messages with `docker compose logs api`.
- If the browser opens but buttons do not work, open the site at `http://localhost:3000` and check `docker compose ps`.
- Ride updates also check the API regularly, so the app can still show updates if the WebSocket is not available.

The current map and route times are examples. Real map routing, payments, and production hosting are not included yet.
