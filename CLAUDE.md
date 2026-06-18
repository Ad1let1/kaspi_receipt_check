# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

A Spring Boot 3.3 / Java 17 service that validates and parses **Kaspi Bank receipts**. It is
self-contained (no third-party receipt-checking middleman) and handles the **two** receipt
types Kaspi produces, routing automatically by inspecting the uploaded PDF. See `README.md`
for the product-level overview.

## Build, test, run

> **Build with JDK 17.** The only system JDK is 25, on which Mockito/ByteBuddy fails. A
> Temurin 17 is installed at `~/jdks/jdk-17.0.19+10`. Maven is at `/opt/homebrew/bin/mvn`.
> Prefix Maven commands with `JAVA_HOME`:

```bash
export JAVA_HOME=~/jdks/jdk-17.0.19+10/Contents/Home

mvn clean test                                   # compile + all tests
mvn -DskipTests compile                          # compile only
mvn -Dtest=PaymentRegistrationServiceTest test   # single test class
mvn -Dtest=PaymentRegistrationServiceTest#registersValidReceipt test   # single method
mvn spring-boot:run                              # run the app (needs Postgres + env, below)
```

Run the app end-to-end:

```bash
docker compose up -d db                          # local PostgreSQL; Flyway applies V1 on boot
APP_API_KEYS=dev-key ANTHROPIC_API_KEY=sk-... TRANSFER_ACCOUNT_NAMES="Your Name" mvn spring-boot:run
curl http://localhost:8080/actuator/health       # no auth
```

There is no separate lint step; rely on the compiler and tests.

## Architecture (the big picture)

The request flow is a **router + two verifiers + one shared registration core**. Reading these
five classes explains the whole system:

- **`ReceiptVerificationService`** (`service/`) — the entry point/facade. Calls
  `PdfReceiptParser`; if a Kaspi QR/URL is found → fiscal path, otherwise (`ReceiptParseException`)
  → transfer path. This QR-presence check is the routing decision.

- **`FiscalReceiptVerifier`** — for QR-bearing fiscal/merchant receipts. Calls `KaspiReceiptClient`
  (WebClient → the **undocumented** `receipt.kaspi.kz`) for authoritative amount/seller/IIN, does
  amount-consistency + seller checks, then hands off to registration.

- **`TransferReceiptVerifier`** — for image-only P2P transfer receipts, which have **no QR, no
  text layer, and no online Kaspi verification**. Uses `TransferReceiptExtractor`
  (`ClaudeTransferReceiptExtractor`, Claude vision API) to OCR the fields, runs
  `TransferTamperInspector` heuristics and a recipient-name check, then hands off to registration.

- **`PaymentRegistrationService`** — shared terminal stage for **both** paths: dedupe by check
  number, age check, amount-vs-price (overpay/underpay/balance accumulation), and persistence.

- **`ReceiptValidator`** — stateless business-rule predicates (seller, recipient, age, overpay,
  amount consistency) used by both verifiers and the registration service.

Cross-cutting:
- **Persistence rule (load-bearing):** only `VALID`, `BALANCE_TOPPED_UP`, and `DUPLICATE`
  register the receipt (write to the `receipt` table). Every other outcome leaves it
  re-submittable. This rule lives in `PaymentRegistrationService` and `VerificationStatus`.
- **`VerificationStatus`** (`web/dto/`) is the stable result enum each path maps to; the API
  always returns 200 with a status (transient failures carry `retryAfter`). Protocol errors
  (4xx/5xx) come from `GlobalExceptionHandler`.
- **Auth:** `ApiKeyAuthFilter` checks `X-API-Key` against `app.security.api-keys` for `/api/**`;
  actuator health is open (`SecurityConfig`).
- **External boundaries are interfaces** so they can be mocked/swapped: `KaspiReceiptClient`
  (+ `KaspiReceiptResponseParser` for JSON-or-HTML) and `TransferReceiptExtractor`.

## Conventions and gotchas

- **No Lombok** — plain Java records/entities (Lombok's processor is unreliable on JDK 25).
- **Claude integration:** default model `claude-opus-4-8` (override `CLAUDE_MODEL`). The PDF is
  sent as a document block with **structured outputs** (typed `TransferReceiptExtraction` POJO).
  The app boots without `ANTHROPIC_API_KEY`; only the transfer path fails at call time without it.
- **`receipt.kaspi.kz` is undocumented** — response may be JSON or HTML. Field selectors in
  `KaspiReceiptResponseParser` and the PDF amount/QR handling are the **calibration points** to
  confirm against real receipts.
- **Tests** use synthetic PDFs built in code (`test/.../support/TestPdfFactory`) and OkHttp
  `MockWebServer` for the Kaspi client. The Claude extractor's live call is not unit-tested;
  verifier tests mock `TransferReceiptExtractor`.
- **Never commit the real receipt PDFs** at repo root — they hold personal data and are
  gitignored (`/*.pdf`); build fixtures in code instead.

## Version control

Commit each completed unit of work with a clear message (end with the `Co-Authored-By: Claude
Opus 4.8` trailer) and push to `origin/main` — the private repo `Ad1let1/kaspi_receipt_check`.
