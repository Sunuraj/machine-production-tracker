# Machine Production Tracker

## 1. Project Overview

**Machine Production Tracker** is a full-stack application for logging, viewing, updating, and deleting hourly injection moulding production data across three fixed machines (**IMM-01**, **IMM-02**, and **IMM-03**). It tracks produced and rejected quantities per machine, shift date, and hour (`0–23`), calculates accepted quantity (`producedQty - rejectedQty`) and reject percentage (`(rejectedQty / producedQty) * 100`), and guarantees one entry per `(machineId, shiftDate, hour)` slot using DynamoDB atomic transactions.

---

## 2. Technology Stack

- **Backend**: Java 17, Maven, AWS Lambda (`RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent>`), AWS SDK for Java v2 (`DynamoDbClient`), built-in `com.sun.net.httpserver.HttpServer`, Jackson JSON, JUnit 5, Mockito.
- **Database**: Amazon DynamoDB Local (`http://localhost:8000`, region `us-east-1`, local test credentials `test` / `test`), modeled with NoSQL Workbench (no Docker, no AWS account).
- **Frontend**: Angular 11, TypeScript, Angular `HttpClient`, Reactive Forms, HTML, CSS.

---

## 3. Architecture

```text
[ Angular 11 UI (:4200) ]
         |
         |  HTTP / JSON (HttpClient + CORS)
         v
[ LocalHttpServer (:8080) ]  <-- Local stand-in for AWS API Gateway
         |
         |  APIGatewayProxyRequestEvent
         v
[ ProductionEntryHandler ]   <-- AWS Lambda RequestHandler (routing & HTTP status mapping)
         |
         |  EntryRequest / params
         v
[ ProductionEntryService ]   <-- Business validation, UUID generation
         |
         |  ProductionRepository interface
         v
[ DynamoDbProductionRepository ] <-- AWS SDK v2 (GetItem, Query, PutItem, TransactWriteItems)
         |
         v
[ DynamoDB Local (:8000) ]   <-- ProductionEntries table + MachineDateIndex GSI
```

---

## 4. Folder Structure

```text
machine-production-tracker/
├── db/
│   └── entries-model.json                          # NoSQL Workbench table & GSI export
├── backend/
│   ├── pom.xml                                     # Java 17 & AWS SDK v2 Maven config
│   └── src/
│       ├── main/java/com/tracker/
│       │   ├── config/
│       │   │   ├── DynamoDbClientFactory.java      # Local DynamoDB endpoint & test credentials
│       │   │   ├── DynamoDbTableSetup.java         # Verifies table exists without overwriting
│       │   │   └── JsonMapper.java                 # Shared Jackson ObjectMapper (rejects decimals for ints)
│       │   ├── exception/
│       │   │   ├── ConflictException.java          # Maps to 409
│       │   │   ├── NotFoundException.java          # Maps to 404
│       │   │   └── ValidationException.java        # Maps to 400
│       │   ├── handler/
│       │   │   └── ProductionEntryHandler.java     # AWS Lambda RequestHandler
│       │   ├── model/
│       │   │   ├── EntryRequest.java               # Input payload DTO
│       │   │   ├── ErrorResponse.java              # Standard JSON error payload
│       │   │   ├── MachineId.java                  # Enum: IMM-01, IMM-02, IMM-03
│       │   │   └── ProductionEntry.java            # Domain model + acceptedQty / rejectPercentage
│       │   ├── repository/
│       │   │   ├── ProductionRepository.java       # Persistence interface
│       │   │   └── DynamoDbProductionRepository.java # GetItem, Query, TransactWriteItems
│       │   ├── server/
│       │   │   ├── LocalHttpServer.java            # Java HttpServer wrapper on port 8080
│       │   │   └── LocalLambdaContext.java         # Minimal AWS Lambda Context
│       │   └── service/
│       │       └── ProductionEntryService.java     # Business rules & UUID generation
│       └── test/java/com/tracker/
│           ├── handler/ProductionEntryHandlerTest.java
│           ├── service/ProductionEntryServiceTest.java
│           └── repository/DynamoDbProductionRepositoryIT.java
├── frontend/
│   ├── package.json
│   └── src/
│       ├── environments/
│       └── app/
│           ├── models/production-entry.model.ts
│           ├── services/production-entry.service.ts
│           └── components/
│               ├── entry-form/                     # Reactive Form (Add, Update, Cancel Edit, New Entry)
│               └── entry-dashboard/                # Filters, KPI cards, hourly table, Edit/Delete
└── README.md
```

---

## 5. Database Schema

Single table **`ProductionEntries`** (`PAY_PER_REQUEST`):
- **Partition Key (`PK`)**: String
- **Sort Key (`SK`)**: String

Two item types live in `ProductionEntries` ([db/entries-model.json](db/entries-model.json)):

1. **Production Entry Item**
   - `PK`: `ENTRY#<entryId>`
   - `SK`: `METADATA`
   - Attributes: `entryId` (String UUID), `machineId` (String), `shiftDate` (String `YYYY-MM-DD`), `hour` (Number `0–23`), `machineDate` (String `<machineId>#<shiftDate>`), `producedQty` (Number), `rejectedQty` (Number)
2. **Slot Lock Item** (prevents duplicate `(machineId, shiftDate, hour)` entries)
   - `PK`: `SLOT#<machineId>#<shiftDate>#<hour>`
   - `SK`: `LOCK`
   - Attributes: `entryId` (String)

---

## 6. DynamoDB GSI Design

- **Index Name**: `MachineDateIndex`
- **Partition Key**: `machineDate` (String, e.g., `IMM-01#2026-12-03`)
- **Sort Key**: `hour` (Number `0–23`)
- **Projection**: `ALL`

### Access Patterns (No `Scan` Used)
- **List entries by machine and date (`GET`)**: `Query` on `MachineDateIndex` with `machineDate = :md` and `scanIndexForward(true)` (returns items sorted ascending by `hour`). Slot-lock items omit `machineDate` and `hour`, so DynamoDB automatically excludes them from `MachineDateIndex` (sparse index).
- **Fetch entry by ID (`PUT` / `DELETE`)**: `GetItem` with `PK = ENTRY#<entryId>` and `SK = METADATA`.
- **Create (`POST`)**: `TransactWriteItems` puts `LOCK` (`attribute_not_exists(PK)`) and `METADATA` atomically (`409 Conflict` on collision).
- **Update (`PUT`)**: Fetches existing item via `GetItem`. Same-slot updates use conditional `PutItem` (`attribute_exists(PK)`); slot changes use `TransactWriteItems` to delete the old `LOCK`, conditionally put the new `LOCK` (`attribute_not_exists(PK)`), and update `METADATA`.
- **Delete (`DELETE`)**: `TransactWriteItems` deletes both `METADATA` (`attribute_exists(PK)`) and its `LOCK` item atomically.

---

## 7. API Documentation

Base URL: `http://localhost:8080`

### `POST /entries` (Create)
Request (`201 Created`):
```json
{
  "machineId": "IMM-01",
  "shiftDate": "2026-12-03",
  "hour": 9,
  "producedQty": 100,
  "rejectedQty": 5
}
```
Response (`201 Created`):
```json
{
  "entryId": "e30870a4-fa84-402f-9513-32349f47f041",
  "machineId": "IMM-01",
  "shiftDate": "2026-12-03",
  "hour": 9,
  "producedQty": 100,
  "rejectedQty": 5,
  "acceptedQty": 95,
  "rejectPercentage": 5.0
}
```

### `GET /entries?machineId=IMM-01&date=2026-12-03` (List)
Both `machineId` and `date` query parameters are required. Returns `200 OK` with a JSON array of entries sorted ascending by `hour`:
```json
[
  {
    "entryId": "e30870a4-fa84-402f-9513-32349f47f041",
    "machineId": "IMM-01",
    "shiftDate": "2026-12-03",
    "hour": 9,
    "producedQty": 100,
    "rejectedQty": 5,
    "acceptedQty": 95,
    "rejectPercentage": 5.0
  }
]
```

### `PUT /entries/{entryId}` (Full Update)
Request (`200 OK`):
```json
{
  "machineId": "IMM-02",
  "shiftDate": "2026-12-03",
  "hour": 10,
  "producedQty": 200,
  "rejectedQty": 10
}
```
Returns `200 OK` with the updated entry, `404 Not Found` if `entryId` does not exist, or `409 Conflict` if the target `(machineId, shiftDate, hour)` slot is occupied.

### `DELETE /entries/{entryId}` (Delete)
Response (`200 OK`):
```json
{
  "message": "Production entry deleted successfully.",
  "entryId": "e30870a4-fa84-402f-9513-32349f47f041"
}
```

### Error Response Format (`400` / `404` / `409` / `500`)
```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "rejectedQty must not be greater than producedQty.",
  "details": [
    "rejectedQty must not be greater than producedQty."
  ]
}
```

---

## 8. Validation Rules

Enforced in `ProductionEntryService` (and strict JSON integer deserialization in `JsonMapper`):
1. `machineId` is mandatory and must be `IMM-01`, `IMM-02`, or `IMM-03`.
2. `shiftDate` is mandatory and must be a valid calendar date in `YYYY-MM-DD` format.
3. `hour` is mandatory and must be an integer between `0` and `23`.
4. `producedQty` is mandatory and must be a non-negative integer (`>= 0`).
5. `rejectedQty` is mandatory and must be a non-negative integer (`>= 0`).
6. Decimal values for `hour`, `producedQty`, or `rejectedQty` are rejected (`400`).
7. `rejectedQty` cannot exceed `producedQty`.
8. Only one entry is allowed per `(machineId, shiftDate, hour)` (`409 Conflict`).

---

## 9. Backend Setup & Run (`localhost:8080`)

Prerequisites: **Java 17** and **Maven 3.9+**.
```powershell
cd d:\machine-production-tracker\backend
mvn compile exec:java
```

---

## 10. Frontend Setup & Run (`localhost:4200`)

Prerequisites: **Node.js 12+** and **Angular CLI 11**.
```powershell
cd d:\machine-production-tracker\frontend
npm install
npm start
```
Open `http://localhost:4200` in your browser.

---

## 11. How to Start DynamoDB Local (`localhost:8000`)

Without Docker:
1. Open **NoSQL Workbench for Amazon DynamoDB** on Windows.
2. Enable **DDB Local** in NoSQL Workbench settings (runs on `http://localhost:8000` using Java 17+).
3. Alternatively, launch the standalone `DynamoDBLocal.jar`:
   ```powershell
   java -Djava.library.path=./DynamoDBLocal_lib -jar DynamoDBLocal.jar -sharedDb -port 8000
   ```
4. Ensure table `ProductionEntries` (`PK` S, `SK` S) and GSI `MachineDateIndex` (`machineDate` S, `hour` N, Projection `ALL`) exist (or import `db/entries-model.json` in NoSQL Workbench).

---

## 12. How to Run Tests

- **Backend unit + DynamoDB Local integration tests** (requires DynamoDB Local on `localhost:8000`):
  ```powershell
  cd d:\machine-production-tracker\backend
  mvn verify
  ```
- **Frontend production build**:
  ```powershell
  cd d:\machine-production-tracker\frontend
  npx ng build --prod
  ```
- **Frontend unit tests**:
  ```powershell
  cd d:\machine-production-tracker\frontend
  npx ng test --watch=false --browsers=ChromeHeadless
  ```

---

## 13. AI Tools and Prompts Used

- **AI Assistant**: Google Antigravity
- **How AI was used**:
  - Architecture & DynamoDB single-table modeling prompts: designing `ProductionEntries`, `MachineDateIndex`, and atomic `TransactWriteItems` slot-lock keys without `Scan`.
  - Backend implementation & review prompts: implementing `LocalHttpServer`, `ProductionEntryHandler`, `ProductionEntryService`, `DynamoDbProductionRepository`, strict decimal rejection (`ACCEPT_FLOAT_AS_INT = false`), and JUnit 5 / Mockito + DynamoDB Local tests.
  - Frontend implementation & verification prompts: building the Angular 11 Reactive Forms dashboard (`EntryFormComponent`, `EntryDashboardComponent`, `ProductionEntryService`), Karma/Jasmine specs, and running end-to-end API smoke checks.

---

## 14. Known Limitations

- **Local-only server & credentials**: `LocalHttpServer` and `DynamoDbClientFactory` are configured for local execution (`localhost:8080`, `localhost:8000`, dummy credentials `test`/`test`) rather than deployed AWS API Gateway/IAM roles.
- **No authentication/authorization**: All endpoints are open on `localhost` with wildcard CORS (`Access-Control-Allow-Origin: *`) for local development.
- **Fixed machine list**: `IMM-01`, `IMM-02`, and `IMM-03` are intentionally fixed in code (`MachineId` enum and `ALLOWED_MACHINES`) per assignment specification rather than stored in a separate DynamoDB table.
- **Concurrent same-ID update/delete**: While slot creation/moves are atomic via `TransactWriteItems`, `PUT` and `DELETE` perform a `GetItem` first to determine the existing slot key before running the transaction.
