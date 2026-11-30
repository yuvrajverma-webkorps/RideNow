# RideNow Frontend

RideNow now has separate pages for the three account types. It is still a lightweight browser app made with HTML, CSS, and JavaScript, but each role has its own dashboard and tools. No Node.js or npm build is needed.

For startup steps, see [Run RideNow on Your Computer](../docs/LOCAL_DEVELOPMENT.md) and [Docker Setup](../docs/DOCKER_SETUP.md). For backend details, see [Backend Guide](../docs/backend/README.md).

## Pages

| Page | Who it is for | Main tools |
| --- | --- | --- |
| `index.html` | Everyone | Choose passenger, driver, or operations; sign in; create passenger or driver account. |
| `rider.html` | Passengers | Global map, address search, pickup/drop-off selection, road route, fare estimates, booking, driver location, trip history, trip status, nearby driver search, profile update, cancel ride. |
| `driver.html` | Drivers | Driver approval guidance, online/offline controls, location sharing, incoming offers, accept/decline, active trip progress, directions, driver/vehicle information. |
| `admin.html` | Administrators | API health, pending driver applications, approve/reject, paginated user list, paginated ride list, sign out. |

The browser sends users to the page that matches the role in their login token. Each dashboard also checks that role before loading account data.

## Sign in, registration, and profiles

- Sign in uses `POST /api/v1/auth/login` and reads the response's `accessToken` field.
- Passenger signup uses `POST /api/v1/passengers/register`. Passengers can view and update their name and phone using `GET` and `PATCH /api/v1/users/me`.
- Driver signup collects the driver and vehicle details together and sends them to `POST /api/v1/drivers/register`. The application starts as pending and an admin must approve it before the driver can go online.
- Admin accounts are created by the backend bootstrap settings. There is no public admin registration API.
- Sign out clears the browser's saved token. The backend does not have a sign-out endpoint because its JWTs are stateless.
- The driver page reads the driver's approval, availability, personal details, and registered vehicle from `GET /api/v1/drivers/me`. The backend does not yet provide an endpoint to edit those driver or vehicle details.

The access token is stored in browser `localStorage` to match the current backend setup. A production release should review token storage and add stronger browser security controls.

## Interactive map and route

The passenger page uses Leaflet with OpenStreetMap tiles. The map opens to a world view and can be panned and zoomed. Passengers can choose which point to set, click the map, search an address, or use the browser's location permission. The selected points are shown as pickup and destination markers.

When both points are selected, the page requests a driving route from OSRM and draws its road geometry. Route distance and time are sent to the RideNow fare endpoint for Economy, Premium, and XL estimates. The selected price and route details are shown before the passenger books.

Current map services are configured in `rider.js`:

- Map tiles: `tile.openstreetmap.org`, with visible OpenStreetMap attribution.
- Address search: user-triggered OpenStreetMap Nominatim search. The page does not send autocomplete requests and waits between searches.
- Driving route: the public OSRM demonstration server.

These public services are useful for a development/demo app, but they have limits and no production service guarantee. OpenStreetMap's public tile servers are best-effort and require attribution and caching; see the [tile usage policy](https://operations.osmfoundation.org/policies/tiles/). Nominatim has a strict one-request-per-second limit and forbids autocomplete on its public service; see the [geocoding policy](https://operations.osmfoundation.org/policies/nominatim/). Before serving real or high-volume traffic, choose a supported provider, buy a service plan, or host the map/geocoding/routing services yourself.

Google Maps is another option. A normal Google Maps setup needs a Google Cloud project, a website-restricted API key, and billing enabled. Google also offers a limited demo key for prototypes, but it is not for production. No Google Maps key is currently configured. See [Google's Maps API key setup](https://developers.google.com/maps/documentation/javascript/get-api-key) and [usage and billing](https://developers.google.com/maps/documentation/javascript/usage-and-billing).

Map tiles, address search, and route requests send map areas, searched addresses, or selected coordinates to those external services. The page tells users that providers are third parties. Do not enter confidential addresses into a development service.

Browser location is available on secure sites (HTTPS) and on localhost during development. The EC2 demo needs HTTPS before passenger or driver location buttons can work in browsers that require a secure connection.

## API connections

The frontend uses the same-origin `/api/` proxy configured in `nginx.conf`. The browser does not need a separate API hostname.

| API | Frontend use |
| --- | --- |
| `GET /api/v1/welcome`, `GET /actuator/health` | Admin service status. |
| `POST /api/v1/auth/login` | All roles sign in. |
| `POST /api/v1/passengers/register` | Passenger account creation. |
| `POST /api/v1/drivers/register` | Driver and vehicle application. |
| `GET /api/v1/users/me`, `PATCH /api/v1/users/me` | Passenger profile. |
| `POST /api/v1/fares/estimate` | Fare for each available vehicle category. |
| `POST /api/v1/rides`, `GET /api/v1/rides`, `GET /api/v1/rides/{id}` | Create, restore, and refresh passenger rides. |
| `PATCH /api/v1/rides/{id}/cancel`, `GET /api/v1/rides/{id}/history`, `GET /api/v1/rides/{id}/driver-location` | Cancel, inspect trip changes, and follow the assigned driver. |
| `GET /api/v1/matching/nearby`, `POST /api/v1/matching/rides/{id}/offers` | Passenger checks nearby supply and starts dispatch. |
| `GET /api/v1/drivers/me` | Driver approval status, availability, profile, and registered vehicle. |
| `PATCH /api/v1/drivers/availability`, `GET/PUT /api/v1/drivers/location` | Driver availability and location sharing. |
| `GET /api/v1/matching/offers/pending`, `POST /api/v1/matching/offers/{id}/accept`, `POST /api/v1/matching/offers/{id}/reject` | Driver offer inbox and decisions. |
| `GET /api/v1/drivers/rides/active`, `GET /api/v1/drivers/rides/{id}` | Driver active trip and assigned offer details. |
| `PATCH /api/v1/drivers/rides/{id}/arriving`, `/start`, `/complete`, `/cancel` | Driver trip progress. |
| `GET /api/v1/admin/drivers/pending`, `PATCH /api/v1/admin/drivers/{id}/verification` | Admin driver review. |
| `GET /api/v1/admin/users`, `GET /api/v1/admin/rides` | Admin paginated account and ride lists. |
| `/ws` (SockJS/STOMP) | Passenger trip status updates; five-second REST polling remains as fallback. |

The frontend only exposes actions that the current backend supports. There is no separate vehicle-edit, admin-account creation, payment, rating, or support-ticket API yet.

## Frontend files

| File | Purpose |
| --- | --- |
| `index.html`, `home.js` | Role selection, public welcome page, signed-in shortcut. |
| `rider.html`, `rider.js` | Passenger dashboard, map, routing, booking, profile, history, tracking. |
| `driver.html`, `driver.js` | Driver dashboard, location, offers, trip progress. |
| `admin.html`, `admin.js` | Admin service overview, verification queue, paginated lists. |
| `core.js` | Shared API client, login/registration dialog, token/session, page guards, notifications, formatting. |
| `styles.css` | Shared visual system, responsive layouts, and accessible focus states. |
| `nginx.conf` | Serves all pages and proxies API, health, and WebSocket connections. |
| `Dockerfile` | Packages the static pages and assets into the Nginx frontend image. |

## Accessibility and responsive layout

The pages use semantic headings, named navigation, labels on form fields, keyboard-focus styling, a real dialog for sign in/registration, live status messages, text labels alongside colored states, and reduced-motion preferences. Layouts adapt for narrow screens. The Leaflet map supports keyboard panning/zooming; address search is also available for choosing places without clicking the map.

## Run the frontend

From the project root, start the whole application with:

```powershell
docker compose up --build
```

Open <http://localhost:3000>. The frontend is served by Nginx in Docker and proxies REST and WebSocket requests to the API service. Serving the HTML files with a basic static server does not provide that proxy.
