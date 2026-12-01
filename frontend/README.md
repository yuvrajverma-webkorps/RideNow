# RideNow Website Guide

This folder contains the pages you open in your browser. The pages are made with HTML, CSS, and JavaScript. These are
the basic languages used to build websites. You do not need Node.js or npm to run them.

For the easiest setup, use [the local run guide](../docs/LOCAL_DEVELOPMENT.md). The complete API and backend rules are
in the [backend guide](../docs/backend/README.md).

## The pages

| File          | Who uses it? | What can they do?                                                                     |
|---------------|--------------|---------------------------------------------------------------------------------------|
| `index.html`  | Everyone     | Sign in, make an account, or choose a role.                                           |
| `rider.html`  | Passengers   | Pick places on the map, see a price estimate, request a ride, and follow the driver.  |
| `driver.html` | Drivers      | Check approval, go online, share location, respond to ride offers, and update a trip. |
| `admin.html`  | Admins       | Review driver applications and look at user and ride lists.                           |

After sign in, RideNow opens the page for that account. The site checks that the signed-in person has the right role
before showing its private data.

## What happens when someone uses RideNow?

```mermaid
flowchart TD
  A[Passenger picks start and destination] --> B[Website finds route and asks for fare estimate]
  B --> C[Passenger requests a ride]
  C --> D[Backend looks for an approved driver nearby]
  D --> E[Driver accepts the offer]
  E --> F[Driver and passenger see trip updates]
  F --> G[Driver completes or cancels the trip]
```

The driver must first apply and be approved by an admin. A driver who is not approved cannot go online or share
location.

## Maps and locations

The passenger page uses **Leaflet**, a JavaScript map library, with map pictures from OpenStreetMap. The map starts with
a world view. A passenger can zoom, click a place, search for an address, or use the browser's location button. When
both places are selected, RideNow asks a demo route service to draw a road route.

The app currently uses:

- OpenStreetMap for map pictures.
- OpenStreetMap Nominatim for address searches.
- OSRM's public demo server for road routes.

These public services are good for practice and small demos. They may be slow or unavailable, and they do not promise
service for a business. The map shows required OpenStreetMap credit. Before a public launch, choose a map provider or
host these services yourself. The [OpenStreetMap map rules](https://operations.osmfoundation.org/policies/tiles/)
and [address search rules](https://operations.osmfoundation.org/policies/nominatim/) explain their limits.

Map searches and selected places are sent to those map providers. The browser asks for location only after someone
chooses **Use my location** or **Go online**. Location needs HTTPS, except on `localhost`. If you open RideNow on a
phone or another computer using the laptop's `http://` address, the browser blocks location and will not show a prompt.
Use a trusted HTTPS address for other devices. RideNow cannot grant browser permission without the user's choice.

No Google Maps key is currently used. Google Maps can be added later; it needs a Google Cloud project, a
website-restricted key, and billing. See
Google's [key setup](https://developers.google.com/maps/documentation/javascript/get-api-key).

## Sign in and account details

- Sign in uses `POST /api/v1/auth/login`.
- Passengers make an account with `POST /api/v1/passengers/register`.
- Drivers apply with `POST /api/v1/drivers/register`, including their vehicle details.
- An admin account is made through the backend's optional setup settings. There is no public admin signup.
- Passengers can read or update their name and phone number with `/api/v1/users/me`.
- Drivers can see their approval, profile, and vehicle details with `/api/v1/drivers/me`. The app does not yet have an
  API to edit driver or vehicle details.
- Sign out removes the saved login token from this browser. There is no server sign-out route.

The browser saves the login token in `localStorage`. This is convenient for a learning project. A public release needs
stronger browser security and HTTPS.

## Backend routes used by the website

The website uses a local web server called Nginx to pass API requests to the Java backend. The browser sends requests to
the same address as the website.

| What the website does                        | API routes                                                                                                                                                             |
|----------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Show whether services are running            | `GET /api/v1/welcome`, `GET /actuator/health`                                                                                                                          |
| Sign in or create accounts                   | `POST /api/v1/auth/login`, `POST /api/v1/passengers/register`, `POST /api/v1/drivers/register`                                                                         |
| View passenger details                       | `GET` and `PATCH /api/v1/users/me`                                                                                                                                     |
| Get a price estimate                         | `POST /api/v1/fares/estimate`                                                                                                                                          |
| Book and view passenger rides                | `POST /api/v1/rides`, `GET /api/v1/rides`, `GET /api/v1/rides/{id}`                                                                                                    |
| View or cancel a trip                        | `GET /api/v1/rides/{id}/history`, `PATCH /api/v1/rides/{id}/cancel`, `DELETE /api/v1/rides/{id}/history`                                                               |
| Find a driver and follow the trip            | `GET /api/v1/matching/nearby`, `POST /api/v1/matching/rides/{id}/offers`, `GET /api/v1/rides/{id}/driver-location`                                                     |
| View driver information and set availability | `GET /api/v1/drivers/me`, `PATCH /api/v1/drivers/availability`                                                                                                         |
| Share the driver's location                  | `PUT` and `GET /api/v1/drivers/location`                                                                                                                               |
| See and answer ride offers                   | `GET /api/v1/matching/offers/pending`, `POST /api/v1/matching/offers/{id}/accept`, `POST /api/v1/matching/offers/{id}/reject`, `GET /api/v1/matching/offers/{id}/ride` |
| Show a driver's active ride and trip steps   | `GET /api/v1/drivers/rides/active`, `GET /api/v1/drivers/rides/{id}`, and `PATCH /api/v1/drivers/rides/{id}/arriving`, `/start`, `/complete`, or `/cancel`             |
| Show or review driver applications           | `GET /api/v1/admin/drivers/pending`, `PATCH /api/v1/admin/drivers/{id}/verification`                                                                                   |
| View admin lists                             | `GET /api/v1/admin/users`, `GET /api/v1/admin/rides`                                                                                                                   |
| Receive live trip updates                    | `/ws` WebSocket connection; the website also checks the API regularly as a backup.                                                                                     |

## Files in this folder

| File                       | What it does                                                                 |
|----------------------------|------------------------------------------------------------------------------|
| `index.html`, `home.js`    | Home page, role choice, sign in, and account creation.                       |
| `rider.html`, `rider.js`   | Passenger map, ride booking, profile, and trip details.                      |
| `driver.html`, `driver.js` | Driver profile, location, offers, and trip steps.                            |
| `admin.html`, `admin.js`   | Admin driver review and user/ride lists.                                     |
| `core.js`                  | Shared sign-in, API requests, page checks, messages, and formatting.         |
| `styles.css`               | Colors, page layout, phone-size layout, and keyboard focus.                  |
| `nginx.conf`               | Serves the pages and connects browser API/WebSocket requests to the backend. |
| `Dockerfile`               | Tells Docker how to package and serve the website.                           |

The pages use labels for form fields, keyboard-friendly controls, visible focus, and layouts that adjust to small
screens. RideNow is still under development. It does not include payments, ratings, customer support, or a production
map service.
