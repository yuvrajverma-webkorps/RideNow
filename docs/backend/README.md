# RideNow Backend Guide

This guide explains the Java part of RideNow in plain language. The backend is the program behind the website. It checks
requests, follows ride rules, saves information, and sends updates to the right people.

## The big picture

```mermaid
flowchart LR
    Browser[Website] -->|HTTP requests + login token| API[Spring Boot Java app]
    API --> MySQL[(MySQL: accounts, rides, offers, history)]
    API --> Redis[(Redis: recent driver locations)]
    API -->|Ride and location updates| Browser
```

The backend is one Java program split into packages by job. This is called a **modular monolith**: one app with
separate, organized parts. The website and backend run as different Docker services. MySQL and Redis also run as
separate services.

### Useful words

| Word              | Simple meaning                                                                                 |
|-------------------|------------------------------------------------------------------------------------------------|
| Controller        | Receives a web request and sends the answer back.                                              |
| Service           | Applies the app's rules, such as who can accept a ride.                                        |
| Repository        | Reads or writes rows in the database.                                                          |
| Entity            | A Java object that represents saved database information.                                      |
| DTO               | The shape of information sent into or out of the API. It keeps database details private.       |
| JWT / login token | A signed pass sent with requests after sign in. It tells the app who signed in and their role. |
| WebSocket         | A connection that can send updates to a browser without waiting for it to ask again.           |

## What happens during a ride?

```mermaid
flowchart TD
  A[Passenger creates a ride] --> B[Ride is saved as REQUESTED]
  B --> C[Passenger starts driver search]
  C --> D{Approved driver nearby?}
  D -- No --> E[NO_DRIVER_AVAILABLE]
  E --> C
  D -- Yes --> F[Driver is reserved and receives an offer]
  F --> G{Driver accepts?}
  G -- Rejects or offer expires --> C
  G -- Accepts --> H[ACCEPTED]
  H --> I[DRIVER_ARRIVING]
  I --> J[IN_PROGRESS]
  J --> K[COMPLETED]
```

The passenger website creates a ride and then asks the backend to find a driver. A driver must be approved and available
to receive an offer. Ride updates are saved in history and sent to the passenger and assigned driver.

## Main folders

Java code is under `src/main/java/com/ridenow/`.

| Folder         | What it handles                                                                 |
|----------------|---------------------------------------------------------------------------------|
| `auth`         | Sign-in endpoint.                                                               |
| `user`         | Passenger accounts, sign-in checks, and passenger profile.                      |
| `driver`       | Driver signup, approval state, availability, and profile.                       |
| `vehicle`      | Driver vehicle information.                                                     |
| `ride`         | Ride booking, ownership, trip steps, and history.                               |
| `matching`     | Searching for drivers, sending offers, accepting/rejecting offers, and retries. |
| `location`     | Saving and reading driver and passenger locations.                              |
| `fare`         | Fare estimate rules and endpoint.                                               |
| `notification` | WebSocket setup and live ride/location updates.                                 |
| `admin`        | Driver review, user/ride lists, and optional first-admin setup.                 |
| `security`     | Login token creation and checking.                                              |
| `config`       | Password encoding and access rules.                                             |
| `common`       | Welcome endpoint and shared error responses.                                    |

## Information the app saves

MySQL is the long-term store. A Flyway migration is a numbered SQL file that changes the database safely; the files are
in `src/main/resources/db/migration/`.

| Record                                      | What it stores                                                                                                                |
|---------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| `User` (`users`)                            | Email, password hash, role, account state, and optional passenger name and phone. Passwords are never saved as plain text.    |
| `DriverProfile` (`driver_profiles`)         | Driver's user account, name, phone, license, approval state, and online state.                                                |
| `Vehicle` (`vehicles`)                      | Driver's make, model, color, plate, and category.                                                                             |
| `Ride` (`rides`)                            | Passenger, optional assigned driver, pickup/drop-off addresses and coordinates, estimate, ride state, and optional retry key. |
| `RideOffer` (`ride_offers`)                 | Which driver got an offer, which ride it belongs to, its state, and its expiry time.                                          |
| `RideStatusHistory` (`ride_status_history`) | Each ride-state change, when it happened, and who caused it. The person can be empty for automatic system changes.            |

IDs are UUIDs, which are long unique values. The API sends them as text. Database enum values are saved as text, too.

### Redis locations

Redis is used for recent locations, not account or ride history.

| Key                                         | What it means                                                             |
|---------------------------------------------|---------------------------------------------------------------------------|
| `ridenow:drivers:locations`                 | Map of driver profile IDs to their latest map positions.                  |
| `ridenow:drivers:last_seen:{driverId}`      | Time when that driver last sent a location. It expires after two minutes. |
| `ridenow:passengers:ride:{rideId}:location` | Passenger's shared pickup location for that ride.                         |

When the time is missing or older than two minutes, the backend treats the driver location as expired and removes it
from the nearby search.

## Roles and states

| Type                | Values                                                                                                                                                                                   | Meaning                                                                                                     |
|---------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------|
| User role           | `PASSENGER`, `DRIVER`, `ADMIN`                                                                                                                                                           | What kind of account signed in.                                                                             |
| Account state       | `ACTIVE`, `BLOCKED`                                                                                                                                                                      | Whether the account can sign in and use the app.                                                            |
| Driver approval     | `PENDING`, `APPROVED`, `REJECTED`                                                                                                                                                        | Admin review result.                                                                                        |
| Driver availability | `OFFLINE`, `AVAILABLE`, `RESERVED`, `ON_TRIP`                                                                                                                                            | Whether a driver can receive offers or is on a trip.                                                        |
| Vehicle type        | `ECONOMY`, `PREMIUM`, `XL`                                                                                                                                                               | Ride category used for fare estimates.                                                                      |
| Offer state         | `PENDING`, `ACCEPTED`, `REJECTED`, `EXPIRED`                                                                                                                                             | What happened to one driver's offer.                                                                        |
| Ride state          | `REQUESTED`, `MATCHING`, `DRIVER_ASSIGNED`, `ACCEPTED`, `DRIVER_ARRIVING`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED_BY_PASSENGER`, `CANCELLED_BY_DRIVER`, `NO_DRIVER_AVAILABLE`, `EXPIRED` | Where the trip is in its journey. `EXPIRED` is defined but is not currently used by the offer timeout flow. |

## API routes

Every route begins with `/api/v1`. A **public** route can be used without signing in. Other routes need a login token
for the listed role. The `{id}` parts are replaced with actual IDs.

### Public routes

| Method and route            | What it does                                                   |
|-----------------------------|----------------------------------------------------------------|
| `GET /welcome`              | Confirms the app is responding.                                |
| `GET /actuator/health`      | Reports whether the API is healthy.                            |
| `POST /auth/login`          | Checks email/password and returns a login token.               |
| `POST /passengers/register` | Creates a passenger account.                                   |
| `POST /drivers/register`    | Creates a driver account, pending driver profile, and vehicle. |
| `POST /fares/estimate`      | Calculates an estimated fare.                                  |

### Passenger routes (need a passenger login)

| Method and route                                               | What it does                                                                                                    |
|----------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------|
| `GET /users/me`                                                | Shows the signed-in passenger's profile.                                                                        |
| `PATCH /users/me`                                              | Changes the passenger's name and phone.                                                                         |
| `POST /rides`                                                  | Creates a ride. May include an `Idempotency-Key` header so retrying a request does not create a duplicate ride. |
| `GET /rides`                                                   | Lists the passenger's rides.                                                                                    |
| `GET /rides/{rideId}`                                          | Shows one of the passenger's rides.                                                                             |
| `PATCH /rides/{rideId}`                                        | Edits a ride while it has no driver assigned.                                                                   |
| `DELETE /rides/{rideId}/history`                               | Hides a finished ride from the passenger's history.                                                             |
| `PATCH /rides/{rideId}/cancel`                                 | Cancels a ride if its current state allows cancellation.                                                        |
| `GET /rides/{rideId}/history`                                  | Shows the ride's state changes.                                                                                 |
| `GET /rides/{rideId}/driver-location`                          | Shows the assigned driver's fresh location during an active trip.                                               |
| `GET /matching/nearby?latitude=...&longitude=...&radiusKm=...` | Finds approved, available drivers near the given map position. Radius defaults to 5 km and can be up to 100 km. |
| `POST /matching/rides/{rideId}/offers`                         | Starts searching for a driver for this ride.                                                                    |
| `PUT /rides/{rideId}/passenger-location`                       | Shares the passenger's current position for that ride.                                                          |
| `DELETE /rides/{rideId}/passenger-location`                    | Stops sharing the passenger's position.                                                                         |

### Driver routes (need a driver login)

| Method and route                                 | What it does                                                            |
|--------------------------------------------------|-------------------------------------------------------------------------|
| `GET /drivers/me`                                | Shows the driver's profile, approval, availability, and vehicle.        |
| `PATCH /drivers/availability`                    | Changes the driver's availability. Only approved drivers may go online. |
| `PUT /drivers/location`                          | Saves the driver's latest location.                                     |
| `GET /drivers/location`                          | Reads the driver's latest location.                                     |
| `GET /drivers/rides/active`                      | Shows the driver's active ride, or returns no content if there is none. |
| `GET /drivers/rides/{rideId}`                    | Shows ride details if the driver is assigned to it.                     |
| `GET /drivers/rides/{rideId}/passenger-location` | Shows the passenger's shared location for an assigned ride.             |
| `GET /matching/offers/pending`                   | Lists the driver's offers that have not expired.                        |
| `GET /matching/offers/{offerId}/ride`            | Shows the ride details for an offer.                                    |
| `POST /matching/offers/{offerId}/accept`         | Accepts a current offer.                                                |
| `POST /matching/offers/{offerId}/reject`         | Rejects a current offer and starts another search if needed.            |
| `PATCH /drivers/rides/{rideId}/arriving`         | Tells the passenger the driver is arriving.                             |
| `PATCH /drivers/rides/{rideId}/start`            | Starts the trip.                                                        |
| `PATCH /drivers/rides/{rideId}/complete`         | Marks the trip complete.                                                |
| `PATCH /drivers/rides/{rideId}/cancel`           | Cancels before the trip starts.                                         |

### Admin routes (need an admin login)

| Method and route                               | What it does                                                |
|------------------------------------------------|-------------------------------------------------------------|
| `GET /admin/drivers/pending`                   | Lists driver applications waiting for review.               |
| `PATCH /admin/drivers/{driverId}/verification` | Approves or rejects a pending driver.                       |
| `GET /admin/users`                             | Shows a paged list of accounts. Passwords are not included. |
| `GET /admin/rides`                             | Shows a paged list of rides.                                |

### Request and response data

The API uses JSON. Important request objects are:

| Request                                                          | Main information sent                                                               |
|------------------------------------------------------------------|-------------------------------------------------------------------------------------|
| `LoginRequest`                                                   | Email and password.                                                                 |
| `PassengerRegistrationRequest`                                   | Email and password.                                                                 |
| `PassengerProfileUpdateRequest`                                  | Name and phone number.                                                              |
| `DriverRegistrationRequest`                                      | Email, password, name, phone, license, and a `VehicleRegistrationRequest`.          |
| `VehicleRegistrationRequest`                                     | Make, model, color, plate, and vehicle type.                                        |
| `RideRequestDTO`                                                 | Pickup/drop-off address and coordinates, estimated distance/time, and vehicle type. |
| `FareCalculationRequest`                                         | Distance, time, and vehicle type.                                                   |
| `DriverLocationUpdateRequest` / `PassengerLocationUpdateRequest` | Latitude and longitude.                                                             |
| `DriverVerificationRequest`                                      | `APPROVED` or `REJECTED`.                                                           |

Important response objects are:

| Response                                                               | Main information returned                                        |
|------------------------------------------------------------------------|------------------------------------------------------------------|
| `LoginResponse`                                                        | Login token, token type, and expiration time.                    |
| `PassengerRegistrationResponse`                                        | New account ID, email, and role.                                 |
| `DriverRegistrationResponse`                                           | Account, driver, and vehicle IDs plus approval state.            |
| `DriverProfileResponse` and `DriverVehicleProfileResponse`             | Driver and vehicle details safe to show in the driver page.      |
| `RideResponseDTO`                                                      | Ride ID, people IDs, route, estimate, status, and creation time. |
| `RideOfferResponse`                                                    | Offer ID, ride ID, driver ID, state, and expiry.                 |
| `RideStatusHistoryResponse`                                            | Previous/new ride state and who changed it.                      |
| `FareCalculationResponse`                                              | Distance, time, vehicle type, and estimated price.               |
| `NearbyDriverResponse`                                                 | Driver ID and distance away.                                     |
| `DriverLocationResponse` / `PassengerLocationResponse`                 | Coordinates and time of update.                                  |
| `AdminUserResponse`, `AdminRideResponse`, `DriverVerificationResponse` | Safe information for admin screens.                              |
| `RideStatusUpdateMessage`, `RideLocationUpdateMessage`                 | Live ride or location update sent over WebSocket.                |

The other DTOs are small data holders used to pass these values between the website, controllers, and services. They do
not contain ride rules.

## Important rules in the code

### Prices

The estimate is calculated like this:

```text
price = (starting price + distance price + time price) x vehicle multiplier
```

The app then applies a minimum price and rounds to two decimal places. Current settings are: starting price 40, 12 per
km, 2 per minute, and minimum 60. Economy uses multiplier 1.0, Premium 1.5, and XL 2.0. These are demo prices, not
payment charges.

### Booking retries

The passenger can send an `Idempotency-Key` when creating a ride. If the same passenger retries with the same key and
same trip details, the backend returns the original ride. If the trip details differ, the backend returns an error. This
helps prevent duplicate bookings when a browser repeats a request.

### Finding and reserving a driver

The backend checks Redis for nearby locations, then checks MySQL to make sure each driver is approved and available. It
searches 5, 10, 20, 50, then 100 km, removes duplicate drivers, and tries the nearest first. It reserves a driver in the
database before creating an offer, so two rides should not reserve the same available driver at the same time.

One offer is sent at a time and lasts 5 minutes. If the driver rejects it or does not answer in time, RideNow frees that
driver and tries another. If nobody is available, the ride becomes `NO_DRIVER_AVAILABLE`. The passenger can try matching
again.

The matcher currently does not check that the driver's vehicle type matches the passenger's selected type. This is a
known demo limitation.

### Driver availability

Drivers begin `OFFLINE` and need admin approval before going online. Matching changes `AVAILABLE` to `RESERVED`.
Starting a ride changes `RESERVED` to `ON_TRIP`. Completing the ride returns the driver to `AVAILABLE`.

### Ride history and live updates

When a ride changes state, the backend saves the change in `RideStatusHistory`. It also sends a WebSocket message to the
passenger and assigned driver. A system action, such as an expired offer, may have no human as the actor.

The WebSocket address is `/ws`. After connecting with a login token, a user can subscribe to
`/user/queue/rides/{rideId}` only if they are the passenger or assigned driver. Browser polling is also used as a
backup. The WebSocket broker lives in the API process, so updates are not saved for later and are not shared between
multiple API servers.

### Location privacy

Driver locations expire after two minutes. A passenger can only request the driver's location for their own ride while
the trip is active. A driver can read passenger location only for their assigned ride, and only when the passenger has
shared it.

## Java classes and what they do

The routes above enter through **controllers**. Controllers call **services** to do the work. Here are the main services
and the jobs their methods perform.

| Class                               | Main methods and jobs                                                                                                                                                                                                                                                                                                                                                                   |
|-------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `UserService`                       | `registerPassenger` creates a passenger account and safely stores the password; `login` checks the password/account and creates a token; `findByEmail` and `emailExists` look up an account.                                                                                                                                                                                            |
| `DriverRegistrationService`         | `registerDriver` creates the driver's account, driver profile, and vehicle together. It checks for duplicate email, phone, license, and plate values.                                                                                                                                                                                                                                   |
| `DriverProfileService`              | `getCurrentProfile` returns the signed-in driver's profile and vehicle.                                                                                                                                                                                                                                                                                                                 |
| `DriverAvailabilityService`         | `updateAvailability` checks that the driver is approved, then changes their availability.                                                                                                                                                                                                                                                                                               |
| `FareCalculationService`            | `calculateFare` checks distance/time, applies the vehicle price and minimum fare, then rounds the result.                                                                                                                                                                                                                                                                               |
| `RideService`                       | `requestRide` checks the passenger, retry key, trip details, and fare before creating a ride; `getRideById` checks ride ownership; `getPassengerRides` returns the passenger's page of rides; `updateUnmatchedRide` edits a ride that has no assigned driver; `hideCompletedRide` hides a finished ride; `getAssignedRide` and `getActiveDriverRide` return rides assigned to a driver. |
| `RideLifecycleService`              | `markArriving`, `startRide`, and `completeRide` move a trip forward; `cancelByPassenger` and `cancelByDriver` apply cancellation rules; `getRideHistory` checks ownership and returns the saved changes.                                                                                                                                                                                |
| `RideStatusHistoryService`          | `transition` saves a ride-state change and prepares a live update. If the state has not changed, it does nothing.                                                                                                                                                                                                                                                                       |
| `NearbyDriverService`               | `findNearbyDrivers` checks the map position and radius, looks up nearby drivers, removes old locations, and sorts the results by distance.                                                                                                                                                                                                                                              |
| `RideMatchingService`               | `findAndOfferDriver` finds and reserves a driver; `acceptOffer` and `rejectOffer` check and answer offers; `getPendingOffers` lists current offers; `getPendingOfferRide` returns offer details; `expireOfferIfPending` handles offers past their deadline.                                                                                                                             |
| `RideOfferExpiryScheduler`          | `expireTimedOutOffers` regularly checks for expired offers and handles each one.                                                                                                                                                                                                                                                                                                        |
| `RideRematchPublisher`              | `rematchAfterCommit` starts another driver search after a rejection or timeout is saved.                                                                                                                                                                                                                                                                                                |
| `DriverLocationService`             | `updateLocation` saves an approved driver's location; `getLocation` reads it; `getActiveRideDriverLocation` checks passenger ownership before sharing a driver's location.                                                                                                                                                                                                              |
| `PassengerLocationService`          | `updateLocation` saves a passenger's shared location; `getForAssignedDriver` lets the assigned driver read it; `stopSharing` removes it.                                                                                                                                                                                                                                                |
| `AdminDriverVerificationService`    | `getPendingDrivers` lists applications; `updateVerification` approves or rejects an application that is still pending.                                                                                                                                                                                                                                                                  |
| `AdminOperationsService`            | `users` and `rides` return pages of safe account and ride information.                                                                                                                                                                                                                                                                                                                  |
| `AdminBootstrapRunner`              | `run` can create the first admin account from environment settings when the app starts.                                                                                                                                                                                                                                                                                                 |
| `RideStatusUpdatePublisher`         | `publishRideStatus` sends a saved status change to the passenger and assigned driver.                                                                                                                                                                                                                                                                                                   |
| `RideTopicAuthorizationInterceptor` | `preSend` checks WebSocket sign-in, allows only ride participants to subscribe, and blocks clients from sending fake ride updates.                                                                                                                                                                                                                                                      |

### Database access and setup classes

| Class                         | What it does                                                                                                                  |
|-------------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| `UserRepository`              | Finds users by email, checks duplicate email/phone, and locks a user while a ride is being created.                           |
| `DriverProfileRepository`     | Finds driver profiles, lists pending drivers, finds nearby-search candidates, and safely changes driver availability.         |
| `VehicleRepository`           | Checks vehicle plate duplicates and saves vehicle records.                                                                    |
| `RideRepository`              | Finds rides by passenger/driver, checks retry keys, lists active rides, and locks rides while their assignment/state changes. |
| `RideOfferRepository`         | Finds offers by driver or ride and lists offers that have expired.                                                            |
| `RideStatusHistoryRepository` | Returns a ride's saved state changes in time order.                                                                           |
| `PasswordConfig`              | Creates the password-hashing tool used by account services.                                                                   |
| `SecurityConfig`              | Sets which routes need a passenger, driver, or admin login.                                                                   |
| `WebSocketConfig`             | Opens `/ws`, sets allowed website addresses, and installs the WebSocket access check.                                         |
| `GlobalExceptionHandler`      | Turns common bad-input errors into simple HTTP error responses.                                                               |
| `RideNowApplication`          | Starts Spring Boot and enables scheduled offer-expiry checks.                                                                 |

The repositories also get basic save/find/delete methods from Spring Data. Entity `generateId` methods make UUIDs for
new records. `RideStatusHistory.prePersist` fills in its time if one was not supplied.

## Security and errors

- Passwords are stored using BCrypt hashing, not plain text.
- Sign-in returns a signed JWT login token. The browser sends it as `Authorization: Bearer <token>`.
- Passenger, driver, and admin routes require the matching role.
- The backend also checks ride ownership and driver assignment; having a valid role alone is not enough to read someone
  else's ride.
- Invalid request fields normally return HTTP `400`. Missing login returns `401`; wrong role returns `403`; missing
  records return `404`; requests that conflict with the current ride state return `409`.
- Admin setup is optional. Set both `ADMIN_BOOTSTRAP_EMAIL` and `ADMIN_BOOTSTRAP_PASSWORD` to create the first admin
  when the app starts. Use a password with at least 12 characters.

## Database changes

Flyway runs the numbered files in `src/main/resources/db/migration/` when the backend starts. In simple terms, the files
are:

| File | Change                                                                                 |
|------|----------------------------------------------------------------------------------------|
| V1   | Add user accounts.                                                                     |
| V2   | Add driver profiles and vehicles.                                                      |
| V3   | Add driver availability.                                                               |
| V4   | Add rides.                                                                             |
| V5   | Add driver ride offers.                                                                |
| V6   | Add ride history.                                                                      |
| V7   | Allow a driver to receive a later offer for a ride they previously rejected or missed. |
| V8   | Store history times more precisely.                                                    |
| V9   | Allow automatic system changes to have no user attached.                               |
| V10  | Add passenger name and phone.                                                          |
| V11  | Add the booking retry key.                                                             |

The backend checks that the database matches these files when it starts. Make future table changes in a new migration
file; do not edit an old migration that may already have run.

## Run and test

The easiest way to start all services is to use the project [local setup guide](../LOCAL_DEVELOPMENT.md). Docker setup
is described in [Docker Setup](../DOCKER_SETUP.md).

To run the Java tests from the project folder:

```powershell
mvn test
```

Or, if you do not have Maven installed:

```powershell
docker run --rm -v "${PWD}:/workspace" -w /workspace maven:3.10.2-eclipse-temurin-21-alpine mvn test
```

The unit tests use pretend database, Redis, and message services. HTTP tests send sample requests to all 38 REST routes
and check responses, role access, and invalid input. The tests do not replace testing with real MySQL/Redis services or
a real browser.

## Current limits

- No payments, receipts, ratings, email/SMS, or customer support tools.
- Map searches and routes use public demo services from the website; the backend does not check their results.
- The backend trusts the trip distance and duration sent by the website when it calculates a fare.
- There is no login rate limit yet.
- Live events are kept in memory, not in a durable message service.
- One EC2 server is suitable for a demo, not a reliable public taxi service.
