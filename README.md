## Application Architecture

The Machine Production Tracker follows a frontend-backend-database architecture.

- **Frontend:** Angular 11 with TypeScript, HTML and CSS.
- **Backend:** Java 17 with AWS Lambda RequestHandler.
- **Local HTTP Server:** Java built-in HttpServer.
- **Database:** DynamoDB Local.
- **AWS SDK:** AWS SDK for Java 2.x.

### Application Workflow

1. The user enters production details through the Angular application.
2. Angular HttpClient sends an HTTP request to the Java backend.
3. The local HTTP server invokes the corresponding Lambda handler.
4. The handler processes the request through the service layer.
5. The service validates the data and communicates with DynamoDB.
6. The backend returns the response to the frontend.

## Database Design

**Table Name:** ProductionEntries

**Primary Key:**
- PK – String (Partition Key)
- SK – String (Sort Key)

**Global Secondary Index:**
- Index Name: MachineDateIndex
- Partition Key: machineDate (String)
- Sort Key: hour (Number)
- Projection: ALL

### Production Entry Item

- PK: ENTRY#<entryId>
- SK: METADATA
- entryId: Unique UUID
- machineId: Machine identifier
- shiftDate: Production date
- machineDate: Machine ID combined with date
- hour: Production hour
- producedQty: Produced quantity
- rejectedQty: Rejected quantity

### Duplicate Prevention

A slot-lock item identifies the machine, date and hour. DynamoDB transactions are used to manage the entry and slot lock atomically and prevent duplicate production records.

The application uses GetItem and Query operations instead of Scan.

## How to Run the Project

### Prerequisites

- Java JDK 17
- Apache Maven 3.9.x
- Node.js 12.x
- npm 6.x
- Angular CLI 11
- NoSQL Workbench

### 1. Start DynamoDB Local

Start the built-in DynamoDB Local instance through NoSQL Workbench.

Ensure the ProductionEntries table and MachineDateIndex are available at localhost:8000.

### 2. Start Backend

```powershell
cd backend
mvn compile exec:java
```

Backend URL: http://localhost:8080

### 3. Start Frontend

Open another terminal:

```powershell
cd frontend
npm install
npm start
```

Frontend URL: http://localhost:4200

### 4. Run Backend Tests

```powershell
cd backend
mvn verify
```

## AI Tools Used

**Tool:** Google Antigravity

AI assistance was used for project scaffolding, implementation guidance, debugging, UI development and test assistance.

### Example Prompts

**Prompt 1 – Backend**

"Create a Java 17 backend using AWS Lambda RequestHandler and DynamoDB Local. Implement POST, GET, PUT and DELETE production entry APIs with validation."

**Prompt 2 – Database**

"Design a DynamoDB table with a primary key and Global Secondary Index to retrieve production entries by machine and date. Prevent duplicate machine, date and hour entries using DynamoDB transactions."

**Prompt 3 – Frontend**

"Create an Angular 11 production tracking dashboard with machine selection, production entry forms, production logs, edit and delete functionality, summary cards and analytics."

### AI Suggestion Changed or Rejected

Add one real example of an AI-generated suggestion that you changed or rejected during development. Explain the original suggestion, your reason, and your final implementation.

## Testing Summary

- Backend unit tests: 25 passed.
- DynamoDB Local integration tests: 1 passed.
- Total backend
