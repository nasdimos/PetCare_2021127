# PetCare_2021127
Εργασία κατανεμημένων συστημάτων-PetCare. ΑΜ 2021127 Δήμος Αθανάσιος.

Theme 5 (PetCare): veterinary appointments and pet medical history. Pet owners register their pets, book
appointments and see visit and vaccination history. Vets set their working hours, confirm or cancel
appointments and record notes, treatments and vaccinations.

## Architecture

Three independent processes that talk over the network:

```
  Browser (Thymeleaf UI, session cookie)          API client / Swagger UI (JWT)
                 │ HTTP                                      │ HTTP
                 ▼                                           ▼
        ┌──────────────────────────────────────────────────────────┐
        │ petcare-app  :8080   (Spring Boot)                       │
        │  web.mvc / web.api  →  service  →  repository (JPA)      │
        │                         │                                │
        │                         └→ port.PetRegistryPort          │
        │                              └→ adapter.registry (HTTP)  │
        └───────────┬──────────────────────────────┬───────────────┘
                    │ JDBC / TCP 5432              │ HTTP/JSON, Bearer token,
                    ▼                              ▼ timeouts + bounded retry
        ┌────────────────────────┐     ┌───────────────────────────────┐
        │ PostgreSQL 16  :5432   │     │ pet-registry  :8081           │
        │ (own process/container)│     │ independent black-box service │
        └────────────────────────┘     │ (published OpenAPI contract)  │
                                       └───────────────────────────────┘
```

| Module | What it is |
|---|---|
| `petcare-app` | The application: Thymeleaf UI, REST API, business logic, JPA persistence |
| `pet-registry` | Mock of a national pet microchip and vaccination registry. Separate Spring Boot process with its own state and API contract. PetCare reaches it only over HTTP. |
| PostgreSQL | Relational database in its own process, reached over JDBC/TCP |

### External service contract (pet-registry)

| Call | Used in flow | Auth |
|---|---|---|
| `GET /api/v1/microchips/{chip}` | Registering a pet with a microchip: PetCare checks that the chip exists, is ACTIVE and the species matches before saving. | public |
| `POST /api/v1/vaccinations` (header `Idempotency-Key`) | Completing a visit: each vaccination of a micro-chipped pet is reported to the registry. | `Authorization: Bearer <REGISTRY_API_TOKEN>` |

Contract docs: http://localhost:8081/swagger-ui.html (and `/v3/api-docs`).

## Run it

### Option A: Docker Compose (all three processes)

```bash
cp .env.example .env        # then edit the values
docker compose up --build
```

### Option B: without Docker

Needs Java 21, Maven and a PostgreSQL server.

```bash
# 1. database
createuser petcare --pwprompt && createdb -O petcare petcare

# 2. secrets for this shell (example values, change them)
export DB_PASSWORD=...  JWT_SECRET=at-least-32-characters-long-secret  REGISTRY_API_TOKEN=...  SEED_DEMO_PASSWORD=demo1234

# 3. build and start both services (two terminals)
mvn clean package
java -jar pet-registry/target/pet-registry.jar
java -jar petcare-app/target/petcare-app.jar
```

For a quick look without PostgreSQL there is an embedded H2 profile (development only, not the "remote DB"):
`java -jar petcare-app/target/petcare-app.jar --spring.profiles.active=local`

### URLs

| What | URL |
|---|---|
| Web UI | http://localhost:8080 |
| Swagger UI (PetCare API) | http://localhost:8080/swagger-ui.html |
| Swagger UI (registry contract) | http://localhost:8081/swagger-ui.html |
| Health | see below |

### Environment variables

| Variable | Used by | Purpose |
|---|---|---|
| `DB_URL` | app | JDBC URL, default `jdbc:postgresql://localhost:5432/petcare` |
| `DB_USER` / `DB_PASSWORD` | app | Database credentials |
| `JWT_SECRET` | app | HMAC key for JWTs (32+ chars). App refuses to start without it. |
| `REGISTRY_URL` | app | Registry base URL, default `http://localhost:8081` |
| `REGISTRY_API_TOKEN` | app + registry | Shared bearer token for the registry's protected calls |
| `SEED_DEMO_PASSWORD` | app | Password of the demo users. If empty, no demo data is loaded. |
| `SEED_ENABLED` | app | `true` (default) loads demo data into an empty database |

No secret is stored in the repository. `.env` is git-ignored; `.env.example` has placeholders.

### Demo data

Loaded once into an empty database. All use the password from `SEED_DEMO_PASSWORD`.

| User | Role | Has |
|---|---|---|
| `maria` | owner | Rex (dog, chip 900000000000001), Luna (cat, chip 900000000000002) |
| `nikos` | owner | Max (dog, chip 900000000000003) |
| `drpapas` | vet | A confirmed appointment with Luna that has already started (ready to "Complete visit") |
| `drioannou` | vet | A requested appointment with Rex |

Free registry chips for new pets: `900000000000004` (cat), `900000000000005` (dog), `900000000000006` (rabbit).
`900000000000009` is reported lost (business rejection demo).

## Roles and business rules

| | Owner | Vet |
|---|---|---|
| Register pets | own only | no |
| Book appointment | for own pets | no |
| Cancel appointment | own, at least 24 h before | own, any time |
| Confirm / complete visit, add notes and vaccinations | no | own appointments |
| See pet history | own pets only (others get 404) | pets with an appointment with them |
| Set working hours | no | yes |

Rules enforced in the service layer (and in the DB where possible):

1. **No overlapping appointments** for a vet or a pet. Fixed 30-minute aligned slots. The vet row is locked
   (`SELECT ... FOR UPDATE`) while booking, and unique constraints on `(vet_id, active_slot)` and
   `(pet_id, active_slot)` reject a double booking at the database level. Cancelled/completed appointments
   free the slot (`active_slot = NULL`).
2. **Minimum intervals**: book at least 2 h ahead; owners cancel at least 24 h before; the same vaccine
   cannot be given to the same pet within 14 days; next due date at least 14 days ahead.
3. **Owners only see their own data**: enforced in services, foreign IDs return 404 (no information leak).
4. Appointments must fall inside the vet's working hours; at most 5 upcoming appointments per owner.

All values are configurable under `petcare.rules.*` in `application.properties`.

## Transactions

`AppointmentService.completeVisit` is one `@Transactional` unit with several related writes: appointment
status → `COMPLETED`, a `VisitRecord`, and one `Vaccination` per vaccine. If any vaccination breaks a rule
after the first writes have been flushed, the whole transaction rolls back (test:
`AppointmentServiceTest.completeVisitRollsBackEverythingWhenALaterRuleFails`).

The registry is called only **after** the commit (`VisitWorkflowService`), because a local DB transaction
cannot undo a remote side effect. Each vaccination then shows its registry status.

## REST API (summary)

Get a token with `POST /api/auth/token` `{"username":"maria","password":"..."}` and send
`Authorization: Bearer <token>`. Full schemas, security and status codes are in Swagger UI.

| Method | Path | Who |
|---|---|---|
| POST | `/api/auth/register`, `/api/auth/token` | anyone |
| GET | `/api/auth/me` | any user |
| GET/POST | `/api/pets` | owner |
| GET | `/api/pets/{id}`, `/api/pets/{id}/history` | owner (own) / vet (own patients) |
| GET/POST | `/api/appointments` | owner books; both list their own |
| POST | `/api/appointments/{id}/confirm`, `/complete` | vet |
| POST | `/api/appointments/{id}/cancel` | owner / vet |
| GET | `/api/vets`, `/api/vets/{id}` | any user |
| PUT | `/api/vets/me/availability` | vet |
| POST | `/api/vaccinations/{id}/sync` | vet (re-send to registry) |

Status codes: 400 invalid input (with `fieldErrors`), 401 no/invalid token, 403 wrong role, 404 not found or
not yours, 409 conflicts with current state (slot taken, wrong status), 422 business rule violated,
502/503/504 registry sent bad data / is down / timed out. Every error uses the same `ApiError` JSON with a
`requestId`.

## Failure handling with the registry

Client settings (`petcare.registry.*`): connect timeout 1 s, read timeout 2 s, max 3 attempts, backoff
200 ms doubling.

| Scenario | GET microchip (pet registration) | POST vaccination (after visit commit) |
|---|---|---|
| Slow response (> 2 s) | Retried up to 3 attempts (safe read). Then 504, pet not saved. | **Not** retried automatically. Status `UNKNOWN`: the registry may already have recorded it. Vet can press "Re-send". |
| 5xx / connection refused | Retried up to 3 attempts, then 503, pet not saved. | Retried up to 3 attempts with the **same Idempotency-Key** (registry de-duplicates), then `FAILED`. |
| Invalid response body | Not retried, 502. | `UNKNOWN` (we cannot tell what happened). |
| Business rejection (404 chip / 422 lost chip) | 422 to the user, distinct from technical errors. | `REJECTED`, not retried. |
| Repeated request | Read-only. | Same Idempotency-Key → registry returns the original registration (200) instead of creating a second one. Same key with a different body → 409. |
| DB failure in complete visit | n/a | Whole local transaction rolls back; registry not called at all. |

### Live fault demo

```bash
export REGISTRY_API_TOKEN=...       # same as the services use
scripts/faults.sh slow-after 1      # next registry call is processed, but answers after 5 s
# complete a visit as drpapas with a vaccination -> status UNKNOWN
scripts/faults.sh none
# press "Re-send" -> SYNCED, "Registry already had it (same request key) - no duplicate created"
scripts/faults.sh down              # registry answers 503
# register a pet with chip 900000000000005 -> "registry unavailable, nothing was saved"
```

Modes: `slow` (delay before processing), `slow-after` (delay after processing), `down` (503), `garbage`
(invalid JSON), `none`.

## Health checks

| Endpoint | Checks | Does not prove |
|---|---|---|
| `GET /api/health` | The app process is up and serving HTTP | Anything about DB or registry |
| `GET /actuator/health/liveness` | Spring context is alive | Dependencies |
| `GET /actuator/health/readiness` | Ready + **database** connection | Registry (the app still works without it) |
| `GET /actuator/health/dependencies` | Database and registry reachability | That registry calls will succeed (it may still be slow) |

## Observability

Each request gets an `X-Request-Id` (or keeps the one sent). It is in every log line (`[req=...]`), in error
responses and is forwarded to the registry, so one action can be followed across both processes.
Registry call latency and outcome are recorded as the metric `petcare.registry.calls`
(`/actuator/metrics/petcare.registry.calls`).

## Tests

```bash
mvn test
```

44 automated tests:

| Test class | Covers |
|---|---|
| `AppointmentServiceTest` | Overlap rule, concurrent booking of the last slot (one wins, one 409), lead time, 24 h cancel rule, working hours, ownership, transactional rollback of complete visit |
| `ApiSecurityTest` | 401 without/with bad token, 403 wrong role, 404 for another owner's pet history, 400/409/422 responses, registry timeout → 504 with nothing saved, OpenAPI published |
| `HttpPetRegistryAdapterTest` | Against a real local HTTP server: timeout, bounded retries for GET, no retry of POST on timeout, 5xx retry with same key, connection refused, invalid body, business rejection |
| `VisitWorkflowTest` | Visit committed even if registry fails; SYNCED / UNKNOWN / FAILED / REJECTED; re-send reuses the idempotency key |
| `RegistryApiTest` (pet-registry) | Token required, idempotency (same key = no duplicate, different body = 409), lost chip, fault injection |

## Project layout

```
pet-registry/                  external black-box service
petcare-app/src/main/java/gr/petcare/
├── domain/                    JPA entities: AppUser, Pet, VetAvailability, Appointment, VisitRecord, Vaccination
├── repository/                Spring Data repositories
├── service/                   business logic and transactions
├── port/                      PetRegistryPort interface (what the app needs from the registry)
├── adapter/registry/          HTTP implementation of the port (timeouts, retries)
├── dto/                       request/response records + DtoMapper
├── security/                  JWT + form login configuration
├── web/api/                   REST controllers + error handler
├── web/mvc/                   Thymeleaf controllers
└── config/                    seed data, health, request id, OpenAPI
```
