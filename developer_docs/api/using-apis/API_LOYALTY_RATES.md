# Loyalty Point Rates API

Reads and sets the loyalty point earning rate (percent of the bill value) for each membership scheme and bill type. It uses the same data as the screen Membership Administration > Manage Discounts > Loyalty Point Rates. Business rules: [loyalty-points.md](../../billing/loyalty-points.md).

## Authentication

- Header `Finance: <api key>`.
- The key must be of type **Finance**. The key must not be retired or expired. Its user must be active.
- `POST` also needs the privilege `LoyaltyRatesManage` for the key user, in that user's current department.

The API works also when `Loyalty Points - Enabled` is off. Rates have no effect until that option is on.

## Endpoints

| Method | Path | Description |
|---|---|---|
| GET | `/api/loyalty-rates` | List active rates. Optional: `membershipSchemeId` |
| GET | `/api/loyalty-rates/membership-schemes` | List membership scheme ids and names |
| POST | `/api/loyalty-rates` | Set one rate |

## List rates

```json
{"status":"success","code":200,"data":[
  {"id":1,"membershipSchemeId":12,"membershipSchemeName":"Gold",
   "billTypeAtomic":"OPD_BILL_WITH_PAYMENT","billTypeLabel":"OPD Bill with Payment","ratePercent":0.5}
]}
```

## Set a rate

```json
{"membershipSchemeId":12,"billTypeAtomic":"OPD_BILL_WITH_PAYMENT","ratePercent":0.5}
```

| Field | Rule |
|---|---|
| `membershipSchemeId` | Required. An active membership scheme. |
| `billTypeAtomic` | Required. Only `OPD_BILL_WITH_PAYMENT` today. |
| `ratePercent` | Required. 0 to 100, at most 3 decimal places. 0 retires the rate. |

The response has the saved values and `action`: `CREATED`, `UPDATED`, `RETIRED` or `NO_CHANGE` (rate 0 and no active rate). A second request for the same scheme and bill type updates the active row.

A new rate records the key user and the time. A retired rate records who retired it and when. As on the screen, a change of an active rate does not record a new user.

## Errors

| Code | Cause |
|---|---|
| 400 | Empty or invalid JSON, a missing field, an unknown scheme, an unsupported bill type, or a rate out of range |
| 401 | No key, unknown key, retired or expired key, inactive user, or a key that is not of type Finance |
| 403 | The key user does not have the privilege `LoyaltyRatesManage` |
| 500 | The server could not complete the request |

```json
{"status":"error","code":400,"message":"The rate must be from 0 to 100 percent."}
```
