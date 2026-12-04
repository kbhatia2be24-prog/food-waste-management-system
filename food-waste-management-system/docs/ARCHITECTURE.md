# Architecture

This document explains how the system is put together and why each choice was made. It is written so that
anyone on the team can defend every decision in a viva without reading the code first.

## The problem

University messes decide how much food to cook from a manual estimate. The estimate is usually made by one
person from memory, so it is consistently too high, and the difference between what is cooked and what is
eaten is thrown away. Occasionally it is too low, and students go without. Neither the waste nor the shortage
is measured, so nothing improves year to year.

The system attacks this in three steps: **measure** what actually happens each meal, **predict** what will
happen at the next meal, and **place that prediction inside the daily workflow** of the person who decides
how much to cook. The last step is the one that matters. A prediction that nobody sees changes nothing.

## The four layers

The system is a multi-tier, service-oriented application with four layers. Each layer talks only to the layer
below it.

```
+-----------------------------------------------------------------+
|  Presentation layer                                              |
|  React 18 + Vite, React Router, Axios, Recharts                  |
|  Student pages, Mess Manager pages, Admin pages                  |
+-----------------------------------------------------------------+
                            |  HTTPS / JSON, JWT bearer token
                            v
+-----------------------------------------------------------------+
|  Application layer                                               |
|  Spring Boot 3.3, Java 17                                        |
|  REST controllers, services (business rules), repositories,       |
|  JWT security, scheduled jobs, ML client with fallback            |
+-----------------------------------------------------------------+
        |  JDBC                                |  HTTP + X-Internal-Api-Key
        v                                      v
+---------------------------+   +--------------------------------+
|  Data layer               |   |  AI / ML service layer          |
|  MySQL 8                  |   |  FastAPI, scikit-learn,         |
|  19 tables, Flyway        |   |  XGBoost, SHAP                  |
|                           |   |  Stateless: no database access  |
+---------------------------+   +--------------------------------+
```

## Data flow

Two flows matter, and the rules about them are strict.

**Operational data.** A student marks attendance, or a manager records what was cooked and what was left.
React sends the change to Spring Boot, Spring Boot validates it and applies the business rules, and the row
lands in MySQL. Nothing else is involved.

**A prediction.** The manager asks for a prediction. Spring Boot assembles the feature payload from what is
already in MySQL (bookings so far, the menu for that meal, the same meal last week, a rolling seven-day
average, the weather and event the manager entered), posts it to the FastAPI service, receives the predicted
attendance and quantities, writes a row into `predictions`, and returns the result to the browser. The
prediction is stored before it is displayed, which is what makes "predicted versus actual" possible later.

Two rules follow from this and are not negotiable:

- **React never calls FastAPI directly.** If the browser could call the model, the prediction would never be
  recorded, the API key would have to live in browser JavaScript where anyone can read it, and there would be
  no single place to apply the fallback. Every prediction the user sees has been through Spring Boot and is
  in the database.
- **FastAPI never writes to MySQL.** The ML service is a pure function: features in, numbers out. It holds no
  session, no user, no row. That is what lets it be restarted, retrained or replaced mid-day without anyone
  noticing, and it is why the backend can keep working when the ML service is down.

## Why the ML service is a separate process

Putting the model inside the Spring Boot application would have been less work. It was rejected for four
reasons.

1. **Language fit.** The modelling libraries this project needs (scikit-learn, XGBoost, SHAP) are Python
   libraries. The Java equivalents are weaker and would have made the model comparison in report Section IX
   much harder to do honestly. Meanwhile Spring Boot is the better tool for transactions, security, scheduling
   and REST, which is the other 90 percent of the system.
2. **Independent retraining and deployment.** A new model version is published by the ML service alone. The
   backend keeps running, unaware, and picks up the new version on its next call. Retraining does not require
   a backend restart, and a backend release does not disturb the model.
3. **Failure isolation.** Model loading is memory-hungry and occasionally slow. In one process, a model
   problem is an application outage. As a separate service, a model problem is a degraded feature: the backend
   times out after three seconds, falls back to a four-week average, marks the prediction `FALLBACK`, and the
   manager still gets a number and can still do their job.
4. **Honest boundaries.** Forcing the prediction across an HTTP boundary made us define the contract
   explicitly (documented in `API.md`), which is what makes it testable with MockWebServer without a Python
   process running.

The cost is real and worth naming: one more process to run, network latency on every prediction, and a
serialisation contract that has to be kept in step at both ends. The contract test is what keeps that cost
manageable.

## The fallback design

The prediction call is the only place where the backend depends on something it does not control, so it is
the only place that needs a defined failure behaviour.

`MlServiceClient` uses a one-second connect timeout and a three-second read timeout. If the ML service is
down, slow, or returns an error, the backend does not propagate the failure. It produces an estimate itself:

1. the quantity the manager planned, if they entered one; otherwise
2. the average prepared quantity for the same mess, meal type and weekday over the last four weeks.

The row is written to `predictions` with `source = FALLBACK` and `waste_risk = UNKNOWN`, so a fallback is
never mistaken for a model result in any later analysis. The UI says plainly: "Prediction service is
unavailable. Showing an estimate based on the last 4 weeks."

The point of the timeouts is that the whole request still returns in about three seconds, which is the
performance requirement. A user waiting on a spinner is a worse outcome than an approximate number clearly
labelled as approximate.

An Actuator health indicator reports the ML service status, so the admin System page can show it before
anyone notices a fallback banner.

## Security model

- Passwords are stored as BCrypt hashes. Nothing else is ever stored.
- Login returns a signed JWT (HS256, secret from the environment). The token carries the user id, email and
  role; it carries no permissions, because permissions are decided server-side on every request.
- Every endpoint is annotated with `@PreAuthorize`. There is no endpoint that is authenticated but unguarded.
- **Mess scoping is enforced in the service layer, not in the UI.** A mess manager holds a `messId`; any
  service method that reads or writes mess-owned data checks it and throws `AccessDeniedException` on a
  mismatch. Hiding a button is a usability decision, not a security control, and the MockMvc tests assert the
  403 directly rather than trusting the navigation.
- Students see only their own mess and their own rows.
- CORS allows exactly the configured frontend origin.
- The ML service accepts requests only with a matching `X-Internal-Api-Key`. It is an internal service and is
  not exposed to the browser.
- No secret is in source control. Everything comes from environment variables, and `.env.example` documents
  the full list.

## Model registry and the promotion gate

Models are versioned on disk under `ml-service/models/v{N}/`, each version holding its three model files, the
feature pipeline and a `metadata.json` recording when it was trained, on how many rows, over what date range,
the full comparison of all four algorithms, which one was selected, and the feature list. `models/active.json`
names the version currently serving.

Retraining does not automatically replace the active model. A new version is promoted only if its attendance
RMSE on the held-out period is **no more than 5 percent worse** than the current active model measured on the
same holdout. Otherwise the old model keeps serving and the API returns the reason it was rejected.

This is deliberate. A retraining pipeline that always accepts the newest model will eventually accept a worse
one, quietly, after a month of unusual data. The gate turns retraining from a hopeful operation into a
checked one, and it doubles as the regression test for the model: the same comparison runs every cycle. An
explicit `force=true` exists for the case where a human has looked and decided anyway.

The holdout is the last 60 days and the split is strictly time-based, never shuffled. Shuffling would let the
model see the future, and the reported accuracy would be a fiction.

## Decisions

These are the choices that were not dictated by the report, with the reasoning, so nobody has to guess later.

| Decision | Choice | Why |
|---|---|---|
| Spring Boot version | 3.3.13, written by hand into `pom.xml` | The specification requires Spring Boot 3.3.x. start.spring.io no longer offers 3.3.x (it serves 4.0+ only), so the project was not generated from it; the Maven wrapper was taken from a generated project and the POM written directly. |
| JDK | Runs on the installed JDK 26, compiles with `--release 17` | The target is Java 17 per the specification. Spring Boot 3.3's managed Lombok and Byte Buddy predate JDK 26 class files, so both are pinned forward in `pom.xml` and Surefire runs with `-XX:+EnableDynamicAgentLoading` for Mockito. Verified: the build and tests pass on this machine. |
| Configuration | One `.env` at the repository root, read by all three services | Three copies of the same database password is how they drift. Spring Boot reads it through `spring.config.import`, FastAPI through python-dotenv, Vite through `envDir`. Only `VITE_`-prefixed keys reach the browser. |
| Weekly menu cycle storage | Not a table | The report fixes the table list, and `menu_items` was already the maximum addition the specification allows. The seed generator holds the cycle while writing history; afterwards the daily job creates a future meal by copying the menu of the same weekday and meal type from the previous week, which is the same behaviour without a new table. |
| Seed data ids | Explicit `id` columns in every seed CSV | Foreign keys have to line up across seventeen files. Generating ids in Python and inserting them verbatim is simpler and far easier to debug than resolving natural keys during the load. |
| Seed passwords | Plain `password` column in `users.csv`, hashed once per distinct value at load | BCrypt is intentionally slow. Hashing ~2000 rows individually takes minutes on every fresh database; hashing the four distinct demo passwords once takes milliseconds. The CSVs are generated artefacts and are not committed. |
| Seed CSVs in git | Ignored, generated by a script | They are large, derived, and regenerate identically from seed 42. The README makes generating them a setup step. |
| JWT storage in the browser | `localStorage`, key `fwms.token` | This is an internal operations tool on a university network, and the alternative (an httpOnly cookie) would require CSRF handling that the report does not describe. The trade-off is recorded here rather than hidden: a cross-site scripting bug would expose the token. |
| ML `/health` | Public; every other ML route requires the key | Health is a liveness probe used by the Actuator indicator and by `start-all`. Requiring a key to ask whether a service is alive makes monitoring harder for no benefit, and the endpoint reveals only the model version. |
| Sprint 0 landing page | An Account page showing real `/api/auth/me` data | The build rules forbid placeholder screens. Rather than ship an empty dashboard shell, every role lands on a page whose content is real from the first sprint; later sprints add pages and move the landing route. |
| Error responses | One `ApiError` shape from a single `@RestControllerAdvice`, including 401 and 403 | Security filters return their own responses by default, so an unauthenticated call would otherwise produce a differently-shaped body than every other error and the frontend would need two parsers. |
| Timestamps | Stored as `TIMESTAMP`, handled as `Instant` in Java, rendered in the browser in local time | One convention end to end. Formatting is a presentation concern and lives in `frontend/src/utils/format.js`. |
| Test database | H2 in MySQL compatibility mode, running the same Flyway migrations | Tests must not need a running MySQL, but they also must not test a different schema than production. Running the real migration file on H2 gives both, and forces the SQL to stay portable. |
| Docker | `docker-compose.yml` is provided but the project runs without it | Docker is not installed on the development machine, so MySQL runs natively and the compose file was validated by inspection only. This is noted so nobody assumes it has been exercised. |

## Layout

```
food-waste-management/
  frontend/      React application (presentation layer)
  backend/       Spring Boot application (application layer)
  ml-service/    FastAPI application (AI/ML layer)
    app/         api, schemas, features, training, registry, anomaly
    models/      versioned model registry, active.json
  database/
    seed/        generated CSV seed files (not committed)
  scripts/       seed generator, start-all, run-all-tests
  tests/e2e/     Selenium system tests
  docs/          this file, API.md, diagrams, traceability, demo script, sprint log
```
