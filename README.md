# Parity Wallet Service

Parity Wallet Service is a REST API for creating currency-specific wallet accounts, reading balances, crediting and debiting funds, and retrieving an immutable transaction history. It is designed as a small ledger service where balance updates and transaction records are committed atomically.

The service runs on port `9092` and uses MySQL for persistence.

## What problem does it solve?

Applications that hold customer, merchant, or platform funds need more than a numeric balance. They must prevent duplicate accounts, reject invalid debits, safely handle retried requests, preserve an audit trail, and avoid lost updates when requests arrive concurrently.

This service addresses those concerns by providing:

- Separate wallet or settlement accounts for customers, merchants, and the platform.
- One currency per account, preventing accidental cross-currency balance changes.
- Atomic credit and debit operations.
- Protection against negative balances and insufficient-funds debits.
- Idempotency for credit and debit requests, so network retries do not apply money movements twice.
- Per-account locking to serialize concurrent balance changes.
- An append-only transaction history with the balance produced by each transaction.
- Database-enforced uniqueness and integrity rules.
- Paginated transaction retrieval, ordered newest first.

## Tech stack

| Technology | Purpose |
|---|---|
| Java 21 | Application language and runtime |
| Spring Boot 4.1.2 | Application framework |
| Spring Web MVC | REST endpoints and JSON serialization |
| Spring Data JPA / Hibernate | Persistence and repository layer |
| Jakarta Validation | Request validation |
| MySQL | Account and transaction storage |
| Flyway | Versioned database schema migrations |
| Lombok | Constructor and entity boilerplate reduction |
| Maven Wrapper | Reproducible build and test commands |
| JUnit 5, Mockito, MockMvc | Unit and controller tests |
| Testcontainers | MySQL integration tests |

## Main functions

### Account management

- Create an `ACTIVE` account with a zero balance.
- Retrieve an account and its current balance.
- Support `CUSTOMER`, `MERCHANT`, and `PLATFORM` owners.
- Support `WALLET` and `SETTLEMENT` account types.
- Support `INR`, `USD`, and `EUR` accounts.
- Prevent duplicate accounts with the same owner, owner type, account type, and currency.

### Balance operations

- Credit an active account with a positive amount.
- Debit an active account when sufficient funds are available.
- Require the request currency to match the account currency.
- Return the resulting balance with every successful transaction.
- Make retries safe through a required UUID `Idempotency-Key` header.

### Transaction history

- Store a transaction for every successful balance change.
- Preserve transaction rows as immutable records through database triggers.
- Return transaction history in reverse chronological order.
- Support zero-based pagination through `page` and `size` query parameters.

## Architecture

```text
HTTP request
    |
    v
AccountController       REST routing, validation, and HTTP status codes
    |
    v
AccountService          Business rules and transactional boundaries
    |
    v
JPA repositories        Account locking and transaction persistence
    |
    v
MySQL + Flyway          Constraints, indexes, immutable ledger records
```

The code is organized into the following packages:

```text
controller/   HTTP endpoints
dto/          Request and response contracts
entity/       Account and wallet transaction domain entities
enums/        Supported account, owner, currency, status, and direction values
exception/    API exception mapping and domain exceptions
repository/   Spring Data JPA repositories
service/      Transactional business logic
```

## Design decisions

### Idempotent money movements

Every credit and debit requires an `Idempotency-Key` UUID. The key is unique within an account. Repeating the same operation with the same key, direction, amount, and reference returns the original transaction with `200 OK` and does not change the balance again. Reusing the key for a different request returns `409 Conflict`.

The currency is validated against the account on every request. Since an account has only one currency, the stored transaction does not need a separate currency column.

### Concurrency control

Credit and debit operations load the account with a pessimistic write lock. This serializes concurrent money movements for the same account and prevents two requests from calculating new balances from the same stale value. The account also has a JPA version field, providing an additional persisted version for update tracking.

### Atomic balance and ledger updates

The account balance update and its transaction record are executed inside one database transaction. Either both changes commit or both roll back. A failed debit therefore cannot leave a partial ledger entry or an incorrect balance.

### Immutable transaction history

Wallet transactions are append-only. MySQL triggers reject updates and deletes, while each row records its `resultingBalance`. This creates an auditable history of successful balance changes.

### Business identity and database constraints

An account is uniquely identified at the business level by:

```text
(owner_id, owner_type, account_type, currency)
```

The application checks this before insertion, and a database unique constraint protects against concurrent duplicate creation. Check constraints also enforce positive transaction amounts and non-negative balances.

### Monetary precision

Balances and transaction amounts use `DECIMAL(19,4)` in MySQL and `BigDecimal` in Java. API amounts accept up to 15 integer digits and 4 fractional digits, avoiding floating-point rounding errors.

## Prerequisites

- Java 21
- MySQL 8 or compatible MySQL installation
- Docker, only if running the Testcontainers integration tests

Maven does not need to be installed because the project includes the Maven Wrapper.

## Configuration and startup

Create the database:

```sql
CREATE DATABASE wallet_db;
```

Set the database credentials in PowerShell:

```powershell
$env:DB_USERNAME = "your_mysql_username"
$env:DB_PASSWORD = "your_mysql_password"
```

On macOS or Linux:

```bash
export DB_USERNAME="your_mysql_username"
export DB_PASSWORD="your_mysql_password"
```

Run the service on Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Run it on macOS or Linux:

```bash
./mvnw spring-boot:run
```

Flyway automatically applies the migrations in `src/main/resources/db/migration`. The API is then available at:

```text
http://localhost:9092
```

Run the test suite on Windows:

```powershell
.\mvnw.cmd test
```

The integration tests use Testcontainers and require a running Docker environment.

## API conventions

Base URL:

```text
http://localhost:9092
```

All request and response bodies use `application/json`. UUID values use the standard hyphenated UUID format. Timestamps in successful responses are ISO-8601 UTC instants.

### Supported enum values

| Field | Values |
|---|---|
| `ownerType` | `CUSTOMER`, `MERCHANT`, `PLATFORM` |
| `accountType` | `WALLET`, `SETTLEMENT` |
| `currency` | `INR`, `USD`, `EUR` |
| `status` | `ACTIVE`, `SUSPENDED`, `CLOSED` |
| `direction` | `CREDIT`, `DEBIT` |

Account status transitions exist in the domain model, but this version of the service does not expose suspend or close endpoints.

## Endpoints

### Create an account

```http
POST /accounts
```

Input JSON:

```json
{
  "ownerId": "d04f7db4-cab6-4c68-85b7-83dd0f60e34c",
  "ownerType": "CUSTOMER",
  "accountType": "WALLET",
  "currency": "INR"
}
```

Expected outcome: `201 Created`

```json
{
  "accountId": "3cc5b8cd-6ddd-4d81-b01d-3781bda16464",
  "ownerId": "d04f7db4-cab6-4c68-85b7-83dd0f60e34c",
  "ownerType": "CUSTOMER",
  "accountType": "WALLET",
  "currency": "INR",
  "balance": 0.0000,
  "status": "ACTIVE",
  "createdAt": "2026-11-27T10:15:30.123456Z"
}
```

All four fields are required. Creating the same business identity again returns `409 Conflict`.

### Get an account

```http
GET /accounts/{accountId}
```

There is no input JSON body. `accountId` is a UUID path parameter.

Expected outcome: `200 OK`

```json
{
  "accountId": "3cc5b8cd-6ddd-4d81-b01d-3781bda16464",
  "ownerId": "d04f7db4-cab6-4c68-85b7-83dd0f60e34c",
  "ownerType": "CUSTOMER",
  "accountType": "WALLET",
  "currency": "INR",
  "balance": 1000.0000,
  "status": "ACTIVE",
  "createdAt": "2026-11-27T10:15:30.123456Z"
}
```

An unknown account returns `404 Not Found`.

### Credit an account

```http
POST /accounts/{accountId}/credit
Idempotency-Key: 0377b004-39cc-4290-b1da-c636f0445d28
Content-Type: application/json
```

Input JSON:

```json
{
  "amount": 1000.0000,
  "currency": "INR",
  "reference": "Initial wallet funding"
}
```

Expected outcome for a new transaction: `201 Created`

```json
{
  "transactionId": "242c8388-e95b-4444-b889-a9e0b758eba0",
  "accountId": "3cc5b8cd-6ddd-4d81-b01d-3781bda16464",
  "direction": "CREDIT",
  "amount": 1000.0000,
  "resultingBalance": 1000.0000,
  "reference": "Initial wallet funding",
  "createdAt": "2026-11-27T10:20:00.123456Z"
}
```

Sending the identical request again with the same `Idempotency-Key` returns the same JSON with `200 OK`; the balance is not credited twice.

### Debit an account

```http
POST /accounts/{accountId}/debit
Idempotency-Key: bb37c6a1-046e-4d74-992f-489c2b143746
Content-Type: application/json
```

Input JSON:

```json
{
  "amount": 250.5000,
  "currency": "INR",
  "reference": "Order payment ORDER-1001"
}
```

Expected outcome for a new transaction: `201 Created`

```json
{
  "transactionId": "af142ebb-bc0d-43e5-a740-5ade42fde9ef",
  "accountId": "3cc5b8cd-6ddd-4d81-b01d-3781bda16464",
  "direction": "DEBIT",
  "amount": 250.5000,
  "resultingBalance": 749.5000,
  "reference": "Order payment ORDER-1001",
  "createdAt": "2026-11-27T10:25:00.123456Z"
}
```

Sending the identical request again with the same `Idempotency-Key` returns the original transaction with `200 OK`. A debit greater than the available balance returns `409 Conflict`.

### List transactions

```http
GET /accounts/{accountId}/transactions?page=0&size=20
```

There is no input JSON body.

Query parameters:

| Parameter | Required | Description |
|---|---|---|
| `page` | No | Zero-based page number; defaults to `0` |
| `size` | No | Number of transactions per page; defaults to `20` |

Expected outcome: `200 OK`

```json
{
  "content": [
    {
      "transactionId": "af142ebb-bc0d-43e5-a740-5ade42fde9ef",
      "accountId": "3cc5b8cd-6ddd-4d81-b01d-3781bda16464",
      "direction": "DEBIT",
      "amount": 250.5000,
      "resultingBalance": 749.5000,
      "reference": "Order payment ORDER-1001",
      "createdAt": "2026-11-27T10:25:00.123456Z"
    },
    {
      "transactionId": "242c8388-e95b-4444-b889-a9e0b758eba0",
      "accountId": "3cc5b8cd-6ddd-4d81-b01d-3781bda16464",
      "direction": "CREDIT",
      "amount": 1000.0000,
      "resultingBalance": 1000.0000,
      "reference": "Initial wallet funding",
      "createdAt": "2026-11-27T10:20:00.123456Z"
    }
  ],
  "pageable": {
    "pageNumber": 0,
    "pageSize": 20,
    "offset": 0,
    "paged": true,
    "unpaged": false
  },
  "totalElements": 2,
  "totalPages": 1,
  "last": true,
  "size": 20,
  "number": 0,
  "first": true,
  "numberOfElements": 2,
  "empty": false
}
```

Transactions are ordered by `createdAt` descending. An unknown account returns `404 Not Found`.

## Input validation

| Input | Rule |
|---|---|
| `ownerId` | Required UUID |
| `ownerType` | Required supported enum value |
| `accountType` | Required supported enum value |
| `currency` | Required supported enum value and must match the account for balance operations |
| `amount` | Required, greater than zero, at most 15 integer digits and 4 fractional digits |
| `reference` | Required, non-blank, maximum 255 characters |
| `Idempotency-Key` | Required UUID header for credit and debit |

## Error responses

Handled validation and domain failures use this structure:

```json
{
  "message": "Insufficient balance",
  "statusCode": 409,
  "timestamp": "2026-11-27T15:55:20.123456"
}
```

Common outcomes:

| HTTP status | Cause | Example message |
|---|---|---|
| `400 Bad Request` | Invalid or missing request field | `amount: must be greater than 0` |
| `400 Bad Request` | Missing or malformed UUID header/path value | Framework-generated bad-request response |
| `404 Not Found` | Account does not exist | `Account not found: {accountId}` |
| `409 Conflict` | Duplicate account business identity | `Account already exists for ownerId=...` |
| `409 Conflict` | Debit exceeds the balance | `Insufficient balance` |
| `409 Conflict` | Request currency differs from account currency | `Currency mismatch: account currency is INR but request currency is USD` |
| `409 Conflict` | Account is suspended or closed | `Account ... is not active; current status: SUSPENDED` |
| `409 Conflict` | Idempotency key reused with a different direction, amount, or reference | `Idempotency key was already used for a different request: ...` |

## Example workflow

1. Create an INR wallet with `POST /accounts`.
2. Save the returned `accountId`.
3. Generate a new UUID and credit the account using it as `Idempotency-Key`.
4. Generate another UUID and debit the account.
5. Read the current balance with `GET /accounts/{accountId}`.
6. Audit the ledger with `GET /accounts/{accountId}/transactions`.

A ready-to-run Postman collection is available at `postman/parity-wallet-service.postman_collection.json`. Its Happy Path folder creates an account, performs credit and debit operations, verifies idempotent replays, and retrieves transaction history.
