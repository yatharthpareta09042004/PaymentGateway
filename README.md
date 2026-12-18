# Payment Gateway Aggregator

A Spring Boot middleware service that provides merchants with **one unified payment API** and dynamically routes each request across multiple mocked payment gateways (**Razorpay**, **Stripe**, **PayPal**). If the selected gateway fails, the system **automatically falls back** to the next available gateway. Every final transaction outcome is persisted to an H2 database, and a lightweight web dashboard displays stats, payment results, and transaction history.

---

## Problem It Solves

Every payment provider has a different API, payload schema, currency unit, and response format. Integrating directly with multiple gateways causes:
- `if (gateway == X)` branching scattered throughout business logic.
- Tight coupling, so adding a new gateway requires modifying existing code everywhere.
- Single points of failure with no automatic failover when a provider goes down.

This aggregator encapsulates each provider behind a common interface, selects gateways dynamically at runtime, and provides built-in fallback resilience.

---

## Architecture

```
 Browser UI / Client
        │  POST /api/pay
        ▼
 PaymentController
        │
        ▼
 PaymentService ──► picks gateway (Strategy) ──► on failure, tries next gateway (Fallback)
        │
        ├──► RazorpayAdapter ─┐
        ├──► StripeAdapter   ─┼──► (mock external gateway)
        └──► PaypalAdapter   ─┘
        │
        ▼
 TransactionRepository ──► H2 database (transactions table)
```

---

## Design Patterns Used

- **Adapter Pattern:** `RazorpayAdapter`, `StripeAdapter`, and `PaypalAdapter` implement `PaymentGateway` and translate the unified `PaymentRequest` into each gateway's native payload format (paise/receipt for Razorpay, cents/lowercase currency/`payment_method_types` for Stripe, nested `purchase_units` for PayPal), logging the translated payload at `DEBUG` level.
- **Strategy Pattern:** `PaymentService` injects all `PaymentGateway` beans into a map and dynamically chooses the adapter at runtime—either by merchant-requested name or automatically via shuffled routing—falling back to remaining strategies on `GatewayException`.

---

## Tech Stack

| Layer | Choice |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 3.4.x |
| Build | Maven |
| Web | Spring Web |
| Persistence | Spring Data JPA + H2 (in-memory) |
| Validation | Spring Validation (Bean Validation) |
| Boilerplate | Lombok |
| API Docs | springdoc-openapi-starter-webmvc-ui (Swagger UI) |
| Testing | JUnit 5 + Mockito |
| Frontend | Plain HTML + CSS + JavaScript (`src/main/resources/static/`) |
| Packaging | Dockerfile (multi-stage) + `docker-compose.yml` |

---

## REST API

Base path: `/api`

| Method | Path | Description | Success |
|---|---|---|---|
| `POST` | `/api/pay` | Process a payment (specific gateway or AUTO) | `200` `PaymentResponse` |
| `GET` | `/api/transactions` | List all transactions (newest first); optional `gateway` and `status` query params | `200` list |
| `GET` | `/api/transactions/{id}` | Fetch one transaction by ID | `200` or `404` |
| `GET` | `/api/stats` | Aggregated statistics (`total`, `successCount`, `failedCount`, `successRate`, `perGateway`) | `200` `StatsResponse` |
| `GET` | `/api/gateways` | Available gateway names | `200` `["RAZORPAY","STRIPE","PAYPAL"]` |

### Sample `curl` Commands

**Pay using a specific gateway:**
```bash
curl -X POST http://localhost:8080/api/pay \
  -H "Content-Type: application/json" \
  -d '{"amount": 500, "currency": "INR", "gateway": "STRIPE", "customerEmail": "a@b.com"}'
```

**Pay using AUTO routing (omit `gateway`):**
```bash
curl -X POST http://localhost:8080/api/pay \
  -H "Content-Type: application/json" \
  -d '{"amount": 1200, "currency": "USD", "customerEmail": "buyer@example.com"}'
```

**List transactions (with optional filters):**
```bash
curl http://localhost:8080/api/transactions
curl "http://localhost:8080/api/transactions?gateway=RAZORPAY&status=SUCCESS"
```

**Get a single transaction:**
```bash
curl http://localhost:8080/api/transactions/1
```

**Get statistics and gateways:**
```bash
curl http://localhost:8080/api/stats
curl http://localhost:8080/api/gateways
```

---

## How to Run

### Locally with Maven
```bash
mvn clean test
mvn spring-boot:run
```

### With Docker Compose
```bash
docker compose up --build
```

---

## URLs After Running

- **App UI:** http://localhost:8080/
- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **H2 Console:** http://localhost:8080/h2-console
  - JDBC URL: `jdbc:h2:mem:paymentdb`
  - Username: `sa`
  - Password: *(empty)*

---

## Configuration

In `src/main/resources/application.properties`:
- `gateway.failure-rate=0.2` controls the simulated random failure probability (20% by default) for each mocked gateway adapter.
- `logging.level.com.example.paymentaggregator.gateway=DEBUG` prints each adapter's translated gateway-specific payload to the console logs.

---

## Viva Explanation

This project is a unified Payment Gateway Aggregator built with Spring Boot that solves the problem of integrating multiple payment providers with incompatible APIs and single-gateway downtime. It exposes one REST endpoint (`POST /api/pay`) so the merchant never has to write gateway-specific `if-else` logic. Internally, it combines two classic design patterns: the **Adapter pattern** translates the common `PaymentRequest` into Razorpay, Stripe, or PayPal formats behind a shared `PaymentGateway` interface, while the **Strategy pattern** lets `PaymentService` dynamically select a gateway at runtime—either the one requested or an auto-selected one—and automatically fall back to the remaining gateways if a `GatewayException` occurs (simulated at a configurable 20% failure rate). Every final transaction result, including which gateway failed first (`fallbackFrom`), is stored in an in-memory H2 database via Spring Data JPA and displayed in real time on a plain HTML/CSS/JS dashboard alongside Swagger UI documentation and Mockito unit tests.
