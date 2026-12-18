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

