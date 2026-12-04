# Model registry directory

The machine learning service reads this directory at startup. The path comes from
`ML_MODELS_DIR` in the repository `.env` file and defaults to `ml-service/models`.

The directory holds two kinds of file:

- `active.json`, the manifest listing every trained version and naming the one to serve.
- One joblib artifact per version, named by the manifest. Artifacts are not committed to
  git; `.gitignore` excludes `ml-service/models/**/*.joblib`.

No model has been trained yet, so `active.json` is absent. While it is absent the service
still starts and answers: `GET /health` reports `active_model_version: null` and
`model_loaded: false`, and `GET /models` returns an empty list.

## Manifest format

```json
{
  "active_version": "2026-03-17-1000",
  "versions": [
    {
      "version": "2026-03-17-1000",
      "algorithm": "XGBRegressor",
      "created_at": "2026-03-17T10:00:00Z",
      "artifact": "attendance-2026-03-17-1000.joblib",
      "metrics": { "mae": 12.4, "rmse": 18.1 }
    }
  ]
}
```

- `version` is required and must be unique. An entry without it is skipped.
- `active_version` must appear in `versions`; if it does not, the service serves no model.
- `artifact` is a file name relative to this directory. The service reports the version as
  loaded only when that file is present.
- `metrics` holds numeric values only; other values are dropped.

A manifest that is missing, unreadable or malformed leaves the registry empty and is
written to the service log. It never stops the service from starting.
