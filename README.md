# CinePass - Cinema Ticket Booking System

CinePass is a Java 21 and Spring Boot microservices application for browsing movies and shows, managing seats, and booking cinema tickets.

## Services

| Service | Responsibility | Local address |
|---|---|---|
| API Gateway | Client entry point, routing, and JWT validation | http://localhost:8085 |
| User Service | Registration, login, profiles, and user administration | Internal: 8081 |
| Movie Service | Movie catalogue | Internal: 8082 |
| Show Service | Shows, screens, and seat availability | Internal: 8083 |
| Booking Service | Booking creation, cancellation, and lookup | Internal: 8084 |
| Eureka Server | Service discovery dashboard | http://localhost:8761 |
| PostgreSQL | Persistent storage for each service | localhost:5432 |

With Docker Compose, only the API Gateway is exposed to other machines by default. PostgreSQL and Eureka are bound to `127.0.0.1`; the application services are reachable through the Compose network.

## Technology

- Java 21, Spring Boot, Spring Cloud Gateway, and Netflix Eureka
- PostgreSQL and Spring Data JPA
- JWT authentication and BCrypt password hashing
- Maven
- Docker and Docker Compose

## Requirements

- Git
- Docker Desktop with Docker Compose v2 (or Docker Engine and the Compose plugin)
- A terminal with OpenSSL available to generate a JWT secret, or another secure random generator

For running services outside Docker, install Java 21, Maven, and PostgreSQL.

## Run with Docker Compose

Clone the repository and enter it:

```powershell
git clone https://github.com/deepak2006gupta/Cinepass-Backend.git
cd Cinepass-Backend
```

Create a local `.env` file in the repository root. It is ignored by Git. Generate a unique database password and a JWT key of at least 32 bytes; for example, in PowerShell with OpenSSL installed:

```powershell
@"
DB_PASSWORD=replace-with-a-strong-database-password
JWT_SECRET=$(openssl rand -base64 48)
ADMIN_EMAIL=admin@example.com
ADMIN_PASSWORD=$(openssl rand -base64 24)
"@ | Set-Content -Encoding ascii .env
```

On the first start, the user service creates this administrator only when both `ADMIN_EMAIL` and `ADMIN_PASSWORD` are set. Use a unique email and keep the generated password private. After the first successful start, remove both `ADMIN_EMAIL` and `ADMIN_PASSWORD` from `.env`, then recreate the user service:

```powershell
docker compose up -d --force-recreate user-service
```

The created administrator remains in the database; removing the bootstrap variables prevents the credentials from being supplied to the service on later starts. If both variables are absent, no administrator is created. If only one is set, the user service fails at startup.

Build the service images, then start the stack:

```powershell
docker compose build
docker compose up -d
```

Check container status and logs:

```powershell
docker compose ps
docker compose logs -f
```

Open the API through http://localhost:8085. The Eureka dashboard is at http://localhost:8761. PostgreSQL is available locally on `127.0.0.1:5432` for development tools. The database and Eureka ports are not published to other machines by this Compose configuration.

To stop the services while retaining database data:

```powershell
docker compose down
```

To remove the database volume and all stored project data as well:

```powershell
docker compose down --volumes
```

The PostgreSQL initialization script creates four databases: `cinepass_user`, `cinepass_movie`, `cinepass_show`, and `cinepass_booking`. The init script runs when the PostgreSQL data volume is first created. If you change it later, existing volumes are not initialized again automatically.

For an installation that already ran the old application, changing the bootstrap code does not remove an administrator already stored in PostgreSQL. Change that account's password immediately before exposing the updated service.

## Run services outside Docker

Each service has its own Maven project and wrapper. Start PostgreSQL and Eureka first, then set the environment variables used by the relevant service. All database-backed services require `DB_PASSWORD`; user-service and api-gateway also require the same `JWT_SECRET` (at least 32 bytes). Services accept optional `DB_URL`, `DB_USERNAME`, and `EUREKA_URL` values; see each service's `src/main/resources/application.properties` for defaults.

From each service directory, run the wrapper:

```powershell
.\mvnw.cmd spring-boot:run
```

Start Eureka first, then user, movie, show, and booking services, and finally the API Gateway. For local development, the defaults expect PostgreSQL on `localhost:5432`, Eureka on `localhost:8761`, and the individual service ports listed above.

## API overview

Requests go through the API Gateway on port `8085`.

| Area | Example endpoints |
|---|---|
| Authentication | `POST /users/register`, `POST /users/login` |
| User profile | `GET/PUT /users/profile`, `PUT /users/change-password`, `DELETE /users/account` |
| Admin users | `GET /admin/users`, `GET /admin/users/{id}`, `PUT /admin/users/{id}/status?enabled=true` |
| Movies | `GET /movies`, `GET /movies/{id}`, `POST /movies`, `PUT /movies/{id}`, `DELETE /movies/{id}` |
| Shows and seats | `GET /shows`, `GET /shows/{id}/seats`, plus show and seat management endpoints |
| Screens | `GET /screens`, `POST /screens` |
| Bookings | `POST /bookings`, `GET /bookings/{id}`, `GET /bookings/{id}/ticket`, `GET /bookings/user/{userId}`, `DELETE /bookings/{id}` |

Registration and login are public. Movie, show, and screen GET requests are public; other requests require `Authorization: Bearer <token>`. The Gateway restricts movie, show, and screen write operations to tokens with the `ADMIN` role. Booking and profile routes require authentication, with ownership checks for user data.

For each protected request, the Gateway also asks User Service to confirm that the account is enabled and the token version is current. Changing a password or email, deactivating an account, or changing account status invalidates previously issued tokens; users must log in again. If User Service is unavailable, the Gateway rejects protected requests with `503 Service Unavailable` rather than accepting a token it cannot check. Tokens issued before this check is deployed must be replaced by logging in again.

To register, send JSON to `POST /users/register`:

```json
{
  "name": "Alex Example",
  "email": "alex@example.com",
  "password": "choose-a-strong-password"
}
```

Then send the same email and password to `POST /users/login`. Use the returned token as a bearer token on protected requests. Do not commit real passwords, JWT secrets, or a populated `.env` file.

## Booking behavior

Request `GET /bookings/{id}/ticket` with a bearer token to retrieve an e-ticket for a confirmed booking. The response includes `ticketReference`, `bookingId`, `showId`, `seatNumber`, and `bookedAt`. Cancelled and other unconfirmed bookings return `409 Conflict`.

The booking flow checks the show and seat, requests a time-limited seat lock from Show Service, and records the booking. It then runs the project's payment-processing step and attempts to confirm the seat. If a cross-service operation fails, the booking service attempts compensating actions; unresolved cases are marked `RECOVERY_REQUIRED`. This project does not integrate a real external payment provider.

## Build and tests

Run a service's test suite from its directory:

```powershell
.\mvnw.cmd test
```

Docker image builds currently skip tests (`mvn -DskipTests package`); run the tests separately before relying on a build.

## Project information

- Course: SOA Programming
- Course code: 24SDCS03A
- Academic year: 2026-2027
