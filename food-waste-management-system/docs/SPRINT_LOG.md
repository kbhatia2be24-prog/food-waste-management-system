# Sprint log

The project is built in eight sprints. Each entry records what the sprint set out to do and what was actually
delivered, so the Agile cycle in the report is visible in the repository rather than only described.

---

## Sprint 0 - Foundation

**Goal.** Put every structural piece in place so that the feature sprints only add features: the monorepo,
version control, the complete database schema, authentication, the React shell, the ML service skeleton, and
realistic seed data for the model to learn from.

**Delivered.**

- Monorepo layout with the four services, git initialised on `main`, one shared `.env` contract documented in
  `.env.example`, a `docker-compose.yml` that runs MySQL (and optionally every service under the `full`
  profile), and the SQL script that creates the database and application user.
- Spring Boot 3.3.13 on Java 17, built with the Maven wrapper. Flyway migration `V1__create_core_tables.sql`
  creates all 15 core tables named in the report plus the four supporting tables the specification allows.
  JPA entities and repositories for all of them, validated against the migration by `ddl-auto=validate`.
  Shared error handling produces one `ApiError` JSON shape for every failure.
- JWT authentication with BCrypt passwords and three roles. `POST /api/auth/login` and `GET /api/auth/me`.
  Method-level security is enabled and mess scoping is enforceable from the service layer, not the UI.
- Synthetic seed data generator producing 15 months of history across three messes, with the attendance,
  weather, event, menu-popularity and go-live patterns the model needs. A `DataSeeder` loads the generated
  CSVs into an empty database on first start.
- FastAPI service with a public `GET /health`, a protected `GET /models`, and the `X-Internal-Api-Key` check.
  It refuses to start without a key configured.
- React 18 application with design tokens, the layout shell, role-based routing, a working login, and an
  Account page that reads real data from `/api/auth/me`.
- `start-all` and `run-all-tests` scripts for both PowerShell and bash. README, architecture notes, API
  reference and the ER diagram.

**Environment notes.** Verified on JDK 26 (compiling to release 17), Node 24, Python 3.13 and a local MySQL
8.0.46. Docker is not installed on the development machine, so the compose file was validated by inspection
rather than by running it.
