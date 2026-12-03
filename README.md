# Machine Production Tracker

A full-stack web application for monitoring and managing hourly production data across multiple injection molding machines.

## Project Overview

Machine Production Tracker helps plant operators record production quantities, track rejected products, monitor machine performance, and analyze production efficiency.

## Features

- **Production Management:** Create, view, update, and delete production entries.
- **Machine Tracking:** Monitor IMM-01, IMM-02, and IMM-03.
- **Hourly Production:** Record production data for each machine and shift hour.
- **Quality Monitoring:** Track accepted and rejected quantities.
- **Dashboard:** View total produced, accepted, rejected, and production efficiency.
- **Analytics:** Visualize production performance using charts.
- **Validation:** Prevent duplicate machine/date/hour entries and invalid quantities.
- **Search and Filtering:** Filter production records by machine and date.

## Technology Stack

| Layer | Technology |
|---|---|
| Frontend | Angular 11, TypeScript, HTML, CSS |
| Backend | Java 17 |
| Serverless Architecture | AWS Lambda Handler |
| Local HTTP Server | Java HttpServer |
| Database | Amazon DynamoDB |
| Local Database | DynamoDB Local |
| AWS SDK | AWS SDK for Java 2.x |
| Testing | JUnit 5, Karma, Jasmine |

## System Architecture

1. Angular frontend sends HTTP requests to the backend.
2. The local Java HTTP server forwards requests to AWS Lambda-style handlers.
3. Lambda handlers process requests and invoke the service layer.
4. The repository layer communicates with DynamoDB Local.
5. The API returns responses to Angular for displaying production data.

## Machines

- IMM-01 – Injection Molding Unit
- IMM-02 – Injection Molding Unit
- IMM-03 – Injection Molding Unit

## API Endpoints

| Method | Endpoint | Description |
|---|---|---|
| POST | `/entries` | Create production entry |
| GET | `/entries?machineId=IMM-01&date=2026-12-03` | Retrieve entries |
| PUT | `/entries/{entryId}` | Update production entry |
| DELETE | `/entries/{entryId}` | Delete production entry |

## Business Validations

- Only IMM-01, IMM-02, and IMM-03 are allowed.
- Produced quantity must be zero or greater.
- Rejected quantity must be zero or greater.
- Rejected quantity cannot exceed produced quantity.
- Only one entry is allowed per machine, date, and hour.
- HTTP 400 is returned for invalid input.
- HTTP 409 is returned for duplicate entries.

## Database Design

**Table:** `ProductionEntries`

**Primary Key:**
- Partition Key: `PK`
- Sort Key: `SK`

**Global Secondary Index:** `MachineDateIndex`
- Partition Key: `machineDate`
- Sort Key: `hour`

The application uses DynamoDB Query and GetItem operations instead of table scans. Transactional writes are used to prevent duplicate production entries.

Database model: `db/entries-model.json`

## Running the Project Locally

### Prerequisites
- Java 17
- Apache Maven
- Node.js and npm
- Angular CLI 11
- DynamoDB Local / NoSQL Workbench

### Start Backend

```powershell
cd backend
mvn compile exec:java
```

Backend URL: `http://localhost:8080`

### Start Frontend

Open another terminal:

```powershell
cd frontend
npm install
npm start
```

Frontend URL: `http://localhost:4200`

Ensure DynamoDB Local is running on port `8000` before starting the backend.

## Testing

### Backend

```powershell
cd backend
mvn verify
```

### Frontend

```powershell
cd frontend
npx ng test --watch=false --browsers=ChromeHeadless
```

### Production Build

```powershell
npx ng build --prod
```

## Project Structure

```text
machine-production-tracker/
│
├── backend/
│   └── Java backend application
│
├── frontend/
│   └── Angular application
│
├── db/
│   └── entries-model.json
│
└── README.md
```

## Future Enhancements

- Real-time machine sensor integration.
- User authentication and role-based access.
- Production alerts and notifications.
- Advanced production reports and exports.

## Author

**Sunuraj**

Full-Stack Machine Production Tracker Project
