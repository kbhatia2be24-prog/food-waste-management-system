# Deploying FWMS

## What can go where

FWMS is three services, and they do not all belong on the same host.

| Service | What it is | Static host? | Where it goes |
|---|---|---|---|
| `frontend/` | React + Vite, builds to static files | **Yes** | Cloudflare Pages or Vercel |
| `backend/` | Spring Boot, Java 17, holds a MySQL pool | **No** | Railway, Render, Fly.io, Azure, any container host |
| MySQL | The database | **No** | The host's managed MySQL, or PlanetScale / Aiven |
| `ml-service/` | FastAPI, optional | Possible | Same host as the backend, or skip it |

Neither Vercel nor Cloudflare Workers has a Java runtime, and a serverless function is the wrong
shape for this backend anyway: it keeps a connection pool, runs Flyway migrations at startup and has
scheduled jobs. It needs a process that stays up.

Cloudflare Containers can run the image, but instances sleep after an idle timeout and wake on a
request, which the four `@Scheduled` jobs do not survive — nothing requests them, so nothing wakes
the container at 00:05 to roll the meal horizon forward. Use it only with `fwms.jobs.enabled=false`
and something else driving those tasks. Cloudflare has no managed MySQL either: D1 is SQLite, which
the Flyway migrations and the MySQL dialect will not run against.

So "deploy to Vercel" means **the frontend on Vercel, the backend somewhere else**. The frontend on
its own is a sign-in page that cannot sign anyone in, so do the backend first.

The ML service is optional. When it is unreachable the backend falls back to a rule-based forecast
and the admin model page says so. Leave it out of a first deployment.

## Order

1. MySQL
2. Backend
3. Frontend on Vercel
4. Point the two at each other

Steps 2 and 3 each need a URL from the other, so step 4 closes the loop.

---

## 1. The database

Create a managed MySQL 8 instance and keep three things: host and port, database name, and the user
and password. Flyway creates the schema on first start — do **not** run `database/create-database.sql`
against it; that script is for a local MySQL and creates the user as well.

## 2. The backend

The repository has `backend/Dockerfile`, a three-stage build: it generates the seed data, builds the
jar with Maven, then copies both into a JRE image. It is built from the **repository root**, not
from `backend/`, because it needs `scripts/generate_seed_data.py` as well as `backend/`.

The seed CSVs themselves are not in the repository — they are 6.7 MB of generated data and
`.gitignore` excludes them — so the image runs the generator during the build. It needs only the
Python standard library and takes about a second.

On Railway, Render or Fly.io: point the service at this repository, set the Dockerfile path to
`backend/Dockerfile` and the build context to the repository root.

Environment variables the backend needs:

| Variable | Value |
|---|---|
| `DB_URL` | `jdbc:mysql://HOST:3306/fwms?serverTimezone=Asia/Kolkata&useSSL=true` |
| `DB_USERNAME` | the database user |
| `DB_PASSWORD` | its password |
| `JWT_SECRET` | a fresh random string, 32+ characters — **not** the one in your `.env` |
| `FRONTEND_ORIGIN` | the Vercel URL, filled in at step 4 |
| `FWMS_SEED_ENABLED` | `true` for a demo with data, `false` for an empty system |
| `FWMS_GO_LIVE_DATE` | `2026-03-17` |
| `ML_BASE_URL` | leave unset unless the ML service is deployed |

Generate the secret with:

```powershell
-join ((48..57) + (65..90) + (97..122) | Get-Random -Count 48 | ForEach-Object { [char]$_ })
```

Seeding loads about 163,000 rows and takes roughly 10–30 seconds on first boot, so allow a generous
start-up timeout and a health check on `/actuator/health`. It is skipped on later starts, because the
loader stops when the `users` table already holds rows.

When it is up, check it:

```powershell
curl.exe https://YOUR-BACKEND-URL/actuator/health
```

## 3a. The frontend on Cloudflare Pages

`frontend/wrangler.toml` sets the project name and `dist` as the output. `frontend/public/_redirects`
holds the client-side-routing rule, and `_headers` the cache policy for fingerprinted assets; Vite
copies both into `dist` on every build.

```powershell
cd frontend
npx wrangler login
npm run build
npx wrangler pages deploy
```

`VITE_API_URL` has to be set **before** `npm run build`, because it is baked into the bundle:

```powershell
$env:VITE_API_URL = "https://YOUR-BACKEND-URL/api"; npm run build
```

For builds run by Cloudflare from the Git repository instead, set the project's root directory to
`frontend`, the build command to `npm run build`, the output directory to `dist`, and add
`VITE_API_URL` under Settings → Environment variables for both Production and Preview.

## 3b. The frontend on Vercel

`frontend/vercel.json` is already in the repository: Vite preset, `dist` output, and the rewrite that
makes deep links such as `/admin/overview` serve `index.html` instead of 404ing on refresh.

In Vercel, import the repository and set **Root Directory** to `frontend`. Leave the build command
and output directory alone — `vercel.json` sets them.

Add one environment variable, for every environment:

| Variable | Value |
|---|---|
| `VITE_API_URL` | `https://YOUR-BACKEND-URL/api` — note the `/api` suffix |

This is read at **build time** and baked into the bundle, so changing it later needs a redeploy, and
anything with a `VITE_` prefix is visible to anyone who loads the site. Never put a secret there.

## 4. Point them at each other

Set `FRONTEND_ORIGIN` on the backend to the exact origin the site is served from, scheme included
and no trailing slash:

```
FRONTEND_ORIGIN=https://fwms.pages.dev
```

It accepts a comma-separated list, which is how you keep local development working at the same time:

```
FRONTEND_ORIGIN=https://fwms.pages.dev,http://localhost:5173
```

Restart the backend. Both hosts give every preview deployment its own URL, so either add the ones
you use here or test against the production URL.

## Checking it worked

1. Open the Vercel URL. The sign-in page should load.
2. Click the **Admin** demo button. If it signs in, the whole chain works.
3. If it does not, open the browser's network tab and look at the login request:

| What you see | What it means |
|---|---|
| 404 on `/api/auth/login` at the site's own domain | `VITE_API_URL` was not set at build time — set it and rebuild |
| CORS error | `FRONTEND_ORIGIN` does not match the site's origin exactly |
| 502 / 504 | the backend is down or still starting — check its logs |
| 401 with "Email or password is incorrect" | the backend is reachable but the seed did not run |

## Costs and limits

Cloudflare Pages and Vercel are both free for a frontend this size. The backend is the part that costs money: it has to stay
running, and free tiers that sleep after inactivity will make the first request after a pause take
30+ seconds while the JVM restarts. A small always-on instance with 512 MB–1 GB of memory is enough.

## Before going public

The seed creates accounts with published passwords, listed on the sign-in page. Anyone with the link
can sign in as an administrator. Before sharing the URL outside your team, either set
`FWMS_SEED_ENABLED=false` and create real accounts, or change the demo passwords and remove the
one-click buttons from `frontend/src/pages/Login.jsx`.
