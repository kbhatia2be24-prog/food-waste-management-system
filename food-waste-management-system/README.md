# AI-based food waste management system for university campuses

University messes decide how much food to cook from a manual estimate, which produces steady overproduction
and occasional shortages, and neither is measured. This system records what actually happens at every meal
(menu, bookings, prepared, served, wasted), predicts demand for the next meal with a machine learning service,
and puts that prediction in front of the person deciding how much to cook. It also turns the resulting data
into waste analytics, menu recommendations, an inventory forecast, and a surplus-food donation workflow, for
three roles: student, mess manager and administrator.

## Architecture

```
+-----------------------------------------------------------------+
|  Presentation      React 18 + Vite            port 5173          |
+-----------------------------------------------------------------+
                         |  JSON over HTTP, JWT bearer token
                         v
+-----------------------------------------------------------------+
|  Application       Spring Boot 3.3, Java 17   port 8080          |
+-----------------------------------------------------------------+
        |  JDBC                          |  HTTP + X-Internal-Api-Key
        v                                v
+------------------------+   +-----------------------------------+
|  Data   MySQL 8  :3306 |   |  AI/ML   FastAPI + scikit-learn    |
|                        |   |          XGBoost, SHAP     :8000   |
+------------------------+   +-----------------------------------+
```

The browser never calls the ML service, and the ML service never touches the database. Full reasoning is in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Prerequisites

| Tool | Version | Notes |
|---|---|---|
| Java | 17 or newer | The build targets Java 17. Newer JDKs work; the POM pins Lombok and Byte Buddy forward for them. |
| Node.js | 20 or newer | Comes with npm. |
| Python | 3.11 or newer | For the ML service and the seed generator. |
| MySQL | 8 | Either installed locally or started with `docker compose up -d mysql`. |
| Maven | not required | Use the bundled wrapper, `backend/mvnw` or `backend\mvnw.cmd`. |

## Setup

### 1. Create the database and user

Run once as MySQL root. On Windows the client is usually not on `PATH`:

```bash
"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe" -u root -p < database/create-database.sql
```

Or open `database/create-database.sql` in MySQL Workbench and execute it. It creates the `fwms` database and
the `fwms` user.

If you prefer Docker, `docker compose up -d mysql` starts MySQL 8 with the same database and user already
created, and you can skip this step.

### 2. Create your .env

```bash
cp .env.example .env
```

Then edit `.env`: set `DB_PASSWORD` to the password you used above, and replace `JWT_SECRET` and
`ML_INTERNAL_API_KEY` with your own random strings. `JWT_SECRET` must be at least 32 characters.
`ML_INTERNAL_API_KEY` must match on both sides, and it does because both services read this one file.

### 3. Generate the seed data

The model needs history to learn from, so the repository ships the generator rather than the data:

```bash
python scripts/generate_seed_data.py
```

This writes CSV files to `database/seed/` covering 15 months of operations across three messes. It is
deterministic, so everyone gets identical data. Run it again with `--end-date 2026-09-17` to reproduce a
specific day exactly.

### 4. Install dependencies

```bash
npm --prefix frontend install
python -m venv ml-service/.venv
ml-service/.venv/Scripts/python.exe -m pip install -r ml-service/requirements.txt
```

On macOS or Linux the last line is `ml-service/.venv/bin/pip install -r ml-service/requirements.txt`.

The backend downloads its own dependencies on first build; nothing to install by hand.

### 5. Run it

Everything at once:

```bash
powershell -File scripts/start-all.ps1
```

On macOS or Linux, `bash scripts/start-all.sh`.

Or one service per terminal:

```bash
cd ml-service && .venv/Scripts/python.exe -m uvicorn app.main:app --port 8000
```

```bash
cd backend && ./mvnw spring-boot:run
```

```bash
npm --prefix frontend run dev
```

On the backend's first start, Flyway creates the schema and the seeder loads the generated CSV files. That
takes a minute or two. It only happens when the database is empty; afterwards the seeder logs that it is
skipping and starts immediately.

| What | Where |
|---|---|
| Application | http://localhost:5173 |
| Backend API | http://localhost:8080 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| ML service docs | http://localhost:8000/docs |

## Demo accounts

All accounts are created by the seed generator.

| Role | Email | Password |
|---|---|---|
| Admin | `admin@fwms.local` | `Admin@123` |
| Mess manager, Hostel A | `manager.a@fwms.local` | `Manager@123` |
| Mess manager, Hostel B | `manager.b@fwms.local` | `Manager@123` |
| Mess manager, Hostel C | `manager.c@fwms.local` | `Manager@123` |
| Student, Hostel A | `student.a1@fwms.local` | `Student@123` |
| Student, Hostel B | `student.b1@fwms.local` | `Student@123` |
| Student, Hostel C | `student.c1@fwms.local` | `Student@123` |

Students `a2`, `a3`, `b2`, `b3`, `c2` and `c3` exist as well, with the same password.

## Running the tests

```bash
powershell -File scripts/run-all-tests.ps1
```

On macOS or Linux, `bash scripts/run-all-tests.sh`. It runs the backend suite, then the ML service suite, and
exits non-zero if either fails. Add `-IncludeE2E` (PowerShell) or `--e2e` (bash) to also run the Selenium
tests, which need all three services running.

Individually:

```bash
cd backend && ./mvnw test
```

```bash
cd ml-service && .venv/Scripts/python.exe -m pytest -q
```

Backend tests run against H2 in MySQL compatibility mode using the same Flyway migrations, so they never need
a running MySQL.

## Folder structure

```
food-waste-management/
  frontend/         React application
  backend/          Spring Boot application
  ml-service/       FastAPI application
    app/            api, schemas, features, training, registry, anomaly
    models/         versioned model registry, active.json
    tests/
  database/
    seed/           generated CSV seed files, not committed
    create-database.sql
  scripts/          generate_seed_data.py, start-all, run-all-tests
  tests/e2e/        Selenium system tests
  docs/             architecture, API, diagrams, traceability, demo script, sprint log
  docker-compose.yml
  .env.example
```

## Troubleshooting

**A port is already in use.** Find and stop whatever holds it.

```bash
powershell -Command "Get-NetTCPConnection -LocalPort 8080 -State Listen | Select-Object OwningProcess"
```

Then `Stop-Process -Id <pid>`. The three ports are 5173, 8080 and 8000; MySQL uses 3306.

**The backend cannot connect to MySQL.** Check the service is running
(`Get-Service MySQL80`), that port 3306 is listening, and that `DB_USERNAME` and `DB_PASSWORD` in `.env` match
the user created in step 1. `Access denied for user 'fwms'` means the password differs; re-run
`database/create-database.sql` with the password you want.

**Flyway reports a checksum mismatch.** A migration file was edited after it had already been applied. During
development, drop and recreate the database (`DROP DATABASE fwms;` then re-run the create script) and start
again.

**The ML service is down.** The application keeps working. Predictions fall back to an average of the last
four matching meals, are stored with source `FALLBACK`, and the screen says so. Check
http://localhost:8000/health, and check the admin System page for the service status. If it will not start,
confirm `ML_INTERNAL_API_KEY` is set in `.env`, since the service refuses to run unprotected.

**A prediction returns 401 between the services.** `ML_INTERNAL_API_KEY` is read from the same `.env` by both
services, so a mismatch means one of them was started with a stale environment. Restart both.

**Login fails for every demo account.** The seeder runs only when the database is empty. If the schema was
created before `database/seed/` existed, the tables are empty: generate the seed data, drop and recreate the
database, and restart the backend.
