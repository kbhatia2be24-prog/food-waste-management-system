# FWMS frontend

React 18 + Vite application shell for the food waste management system.

## Stack

- React 18.3 with React Router 6, plain JavaScript (no TypeScript)
- Axios for the HTTP client, dayjs for dates, Recharts for the charts added in later sprints
- Plain CSS only: design tokens in `src/styles/tokens.css`, one `.css` file next to each component

## Configuration

Vite reads the single shared `.env` at the repository root (`envDir: '..'`). The only variable the browser
receives is `VITE_API_BASE_URL`, which points at the Spring Boot API. When it is not set the client falls
back to `http://localhost:8080`, the port the backend uses by default.

## Commands

```
npm install
npm run dev      # dev server on http://localhost:5173
npm run build    # production build into dist/
npm run preview  # serve the production build
npm run lint     # eslint with zero tolerance for warnings
```

## What exists in Sprint 0

- `/login` - email and password sign in against `POST /api/auth/login`
- `/account` - the signed in user's details from `GET /api/auth/me`, for all three roles
- Application shell: top bar, role based sidebar navigation, protected routes and role routing
- Shared components in `src/components` used by the pages above and by later sprints

The sidebar lists only pages that exist. Dashboards, daily entry, bookings and reports arrive in later sprints.

## Layout

```
src/api         axios instance, auth calls, error message helpers
src/auth        token storage, auth context, role labels
src/routes      route guards and the per role landing route
src/layout      app shell: top bar, sidebar, navigation items
src/components  shared UI components
src/pages       login, account, not found
src/styles      design tokens and global styles
src/utils       date, currency and quantity formatting
```
