# API reference

Two services expose HTTP APIs. The browser talks only to Spring Boot; Spring Boot is the only caller of the
ML service.

- Spring Boot, interactive: `http://localhost:8080/swagger-ui.html`
- Spring Boot, raw OpenAPI: `http://localhost:8080/v3/api-docs`
- ML service, interactive: `http://localhost:8000/docs`

This file documents the stable contracts by hand. Swagger is generated from the code and is the place to
explore request and response bodies in detail.

> Sprint 0 delivers authentication, health and the model registry stub. Each later sprint adds its endpoints
> to this file as it lands, so the sections below grow rather than being written up front.

---

## Spring Boot (application layer)

Base URL `http://localhost:8080`. All paths are under `/api` except Actuator and the OpenAPI documents.

### Conventions

Authentication is a bearer token:

```
Authorization: Bearer <jwt>
```

Every failure, including 401 and 403, returns the same shape:

```json
{
  "timestamp": "2026-09-17T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "The request contains invalid values.",
  "path": "/api/auth/login",
  "fieldErrors": {
    "email": "Enter an email address."
  }
}
```

`fieldErrors` is present only on a 400 caused by bean validation; otherwise it is absent.

| Status | When |
|---|---|
| 400 | Request body failed validation. `fieldErrors` names each field. |
| 401 | No token, an expired or invalid token, or a failed login. |
| 403 | Authenticated, but the role or the mess does not permit the action. |
| 404 | The referenced record does not exist. |
| 409 | The action conflicts with existing data, for example a duplicate booking. |
| 422 | A business rule refused the action, for example booking after the cutoff. |
| 500 | Unexpected server error. The message is generic; details are logged, not returned. |

Paged list endpoints return:

```json
{ "content": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0 }
```

### Authentication

#### `POST /api/auth/login`

Public. Exchanges credentials for a token.

Request:

```json
{ "email": "manager.a@fwms.local", "password": "Manager@123" }
```

Response `200`:

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "expiresAt": "2026-09-18T04:30:00Z",
  "user": {
    "id": 2,
    "fullName": "Rajesh Kumar",
    "email": "manager.a@fwms.local",
    "role": "MESS_MANAGER",
    "messId": 1,
    "messName": "Hostel A Mess",
    "messLocation": "North Campus",
    "student": null
  }
}
```

A wrong email, a wrong password and an inactive account all return the same `401` with
`"Email or password is incorrect."`, so the endpoint does not reveal which accounts exist.

#### `GET /api/auth/me`

Requires a token. Returns the `user` object above, unwrapped. The frontend calls it on load to re-validate a
stored token, so a revoked or expired session is detected before any page renders.

For a student, `student` is populated and the mess fields describe their mess:

```json
{
  "id": 42,
  "fullName": "Ananya Sharma",
  "email": "student.a1@fwms.local",
  "role": "STUDENT",
  "messId": 1,
  "messName": "Hostel A Mess",
  "messLocation": "North Campus",
  "student": { "id": 7, "rollNumber": "1024030007", "hostel": "Hostel A", "yearOfStudy": 2 }
}
```

### Operations

`GET /actuator/health` reports the application, the database and, once Sprint 3 lands, the ML service as a
custom health indicator.

---

## FastAPI (AI/ML service layer)

Base URL `http://localhost:8000`. Called only by Spring Boot.

### Authentication

Every endpoint except `GET /health` requires the shared internal key:

```
X-Internal-Api-Key: <value of ML_INTERNAL_API_KEY>
```

A missing or wrong key returns `401`:

```json
{ "detail": "Invalid or missing internal API key." }
```

The service refuses to start if `ML_INTERNAL_API_KEY` is not set, so it can never come up unprotected.

Validation failures return `422` with FastAPI's standard error body.

### `GET /health`

Public liveness probe, used by `start-all` and by the backend health indicator.

```json
{ "status": "ok", "active_model_version": "v1", "model_loaded": true }
```

Before any model has been trained, `active_model_version` is `null` and `model_loaded` is `false`. The service
is still healthy in that state; it simply has nothing to serve yet.

### `GET /models`

Lists every trained version with its metrics, and names the active one. Returns
`{ "versions": [], "active": null }` on a fresh installation.

### Endpoints arriving in Sprint 3

The prediction contract is fixed and is reproduced here so the backend client and its MockWebServer contract
test can be written against it.

`POST /predict` request:

```json
{
  "mess_id": 1, "date": "2026-08-20", "meal_type": "DINNER",
  "menu_items": ["Paneer Butter Masala", "Yellow Dal", "Plain Rice"],
  "registered_students": 800, "bookings": 742, "previous_attendance": 720,
  "same_meal_last_week_attendance": 731, "rolling_7d_attendance": 718.4,
  "weather": "RAINY", "event_type": "NONE",
  "rolling_served_kg_per_student": 0.205, "baseline_qty_kg": 170.0
}
```

`POST /predict` response:

```json
{
  "predicted_attendance": 735, "recommended_qty_kg": 150.0, "expected_waste_kg": 8.0,
  "baseline_qty_kg": 170.0, "reduction_percent": 11.8, "waste_risk": "HIGH",
  "message": "High chance of food waste at dinner on 20 Aug 2026. Reduce preparation by 12% (170 kg to 150 kg).",
  "top_factors": ["Rainy weather: +14 students", "Paneer on menu: +11 students", "Bookings: 742"],
  "model_version": "v1"
}
```

Also in Sprint 3 and later: `POST /predict/batch`, `POST /train`,
`GET /models/active/feature-importance`, and `POST /anomalies`.
