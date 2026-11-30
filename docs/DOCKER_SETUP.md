# Run RideNow with Docker

Docker Compose starts the whole RideNow application: the website, Java API, MySQL database, and Redis. The API also
handles WebSocket connections, so there is no separate WebSocket service.

For simple local use, see [Run RideNow on Your Computer](LOCAL_DEVELOPMENT.md). For AWS EC2 steps,
see [EC2 Deployment](EC2_DEPLOYMENT.md).

## How the parts connect

```mermaid
flowchart LR
  Browser[Browser :3000] --> Web[Website and Nginx]
  Web -->|/api and /ws| API[Java API :8082]
  API --> MySQL[(MySQL :3306)]
  API --> Redis[(Redis :6379)]
  MySQL --- DBVol[(Database volume)]
  Redis --- RedisVol[(Redis volume)]
```

Inside Docker, the parts find each other by the names `api`, `mysql`, and `redis`. The browser connects to the website.
The website passes API and WebSocket requests to the API.

## What you need

- Docker Desktop running on Windows or Mac, or Docker Engine and Docker Compose on Linux.
- A web browser.
- Internet access the first time, so Docker can download the files it needs.
- Free computer ports: `3000`, `8083`, `3308`, and `6379`.

You do not need to install Java, Maven, Node.js, MySQL, or Redis on your computer for this setup.

Check that Docker is ready:

```powershell
docker --version
docker compose version
```

## 1. Create your settings file

Open a terminal in the project folder. If there is no `.env` file yet, copy the example:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

The example has local-only passwords. They are okay for a private computer, but change them before putting RideNow on
the internet. Keep `.env` private; do not commit it or share it.

These three settings must have values:

| Setting               | What it is for                        |
|-----------------------|---------------------------------------|
| `MYSQL_ROOT_PASSWORD` | MySQL administrator password          |
| `MYSQL_PASSWORD`      | RideNow database password             |
| `JWT_SECRET`          | Key the API uses to sign login tokens |

The other settings in `.env.example` already have local defaults. They let you change the database name, optional admin
login, and computer ports.

## 2. Start RideNow

Build the images and start all parts:

```powershell
docker compose up --build
```

Leave that window open while using the app. To start RideNow in the background instead:

```powershell
docker compose up --build -d
```

Open <http://localhost:3000> in your browser. Check the API at <http://localhost:8083/actuator/health>. A healthy API
responds with `"status":"UP"`.

MySQL and Redis start first. The API waits until they are ready, then creates or updates the database tables. The
website starts and forwards API and WebSocket requests to the API.

## Services and ports

| Part                   | Port inside Docker | Port on your computer |
|------------------------|-------------------:|----------------------:|
| Website / Nginx        |               `80` |                `3000` |
| Java API and WebSocket |             `8082` |                `8083` |
| MySQL                  |             `3306` |                `3308` |
| Redis                  |             `6379` |                `6379` |

The ports on your computer can be changed in `.env`. The ports inside Docker should stay as shown.

## Helpful commands

Run these from the project folder:

```powershell
# See which parts are running
docker compose ps

# Read messages from all parts
docker compose logs -f

# Read messages from just one part
docker compose logs -f api

# Stop RideNow and keep saved database data
docker compose down

# Start again after changing code
docker compose up --build -d
```

`docker compose down` keeps the database. To delete the database and Redis data too, run:

```powershell
docker compose down -v
```

This deletes saved RideNow data and cannot be undone.

## If something goes wrong

- **A password or `JWT_SECRET` is missing:** Make sure `.env` is in the project folder and those settings are filled in.
- **A port is already being used:** Stop the other program using it, or choose a different port in `.env`.
- **The API will not start:** Run `docker compose logs api` and read the last error messages.
- **MySQL or Redis is not ready:** Run `docker compose ps`, then check `docker compose logs mysql` or
  `docker compose logs redis`.
- **The page opens but requests fail:** Open RideNow at `http://localhost:3000`, then check
  `docker compose logs frontend api`.
- **The app does not remember earlier data:** Make sure you used `docker compose down`, not `docker compose down -v`.

## Note about public hosting

This setup is good for local development and demos. A public app also needs HTTPS, strong private passwords, backups,
and monitoring. See the [EC2 Deployment guide](EC2_DEPLOYMENT.md) for a simple demo deployment and what to improve
before real customers use it.
