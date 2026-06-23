# kaspi_receipt_check

Self-contained Spring Boot service for **validating Kaspi Bank fiscal receipts**.

Accepts a receipt PDF, extracts the Kaspi verification URL from the embedded QR code, calls
`receipt.kaspi.kz` for the authoritative amount/seller/IIN, runs business rules, deduplicates,
and persists accepted receipts. No external AI API required.

## How it works

1. **Parse the PDF** (Apache PDFBox + ZXing) — finds the Kaspi URL in the text layer, link
   annotations, or QR code image. Handles both URL formats Kaspi produces:
   - new: `/web/fiscal?i=...&f=...&s=...&t=...`
   - old: `/web?extTranId=...&sale_date=...`
2. **Call Kaspi** — `GET receipt.kaspi.kz{path}` (follows redirect, parses the Nuxt
   `__NUXT_DATA__` JSON embedded in the HTML response).
3. **Validate** — amount cross-check, seller/IIN match, age limit, overpay cap.
4. **Register** — dedupe by check number, partial-payment balance accumulation, persist.

Only fiscal receipts (with a QR code) are supported. PDFs without a QR return `UNREADABLE_PDF`.

## Tech stack

Java 17 · Spring Boot 3.3 · Spring MVC + WebClient · Spring Data JPA · PostgreSQL · Flyway ·
Apache PDFBox 3 · ZXing · Jsoup · Spring Security (open, no auth) · JUnit 5 + Mockito + MockWebServer.

## Build & test

> **Use JDK 17.** Maven is at `/opt/homebrew/bin/mvn`. Temurin 17 is at `~/jdks/jdk-17.0.19+10`.

```bash
export JAVA_HOME=~/jdks/jdk-17.0.19+10/Contents/Home
mvn clean test                                 # compile + all tests
mvn -Dtest=PaymentRegistrationServiceTest test # single test class
```

## Run locally

```bash
docker compose up -d db          # start PostgreSQL (Flyway creates schema on boot)
export JAVA_HOME=~/jdks/jdk-17.0.19+10/Contents/Home
mvn spring-boot:run
```

Health check:

```bash
curl http://localhost:8080/actuator/health
```

Web UI: open **http://localhost:8080** in a browser.

## API

No authentication required.

### `POST /api/v1/receipts/verify`

**Multipart (PDF upload):**

```bash
curl -X POST http://localhost:8080/api/v1/receipts/verify \
  -F "file=@receipt.pdf" \
  -F "userId=123456789" \
  -F "price=5000" \
  -F "iin=123456789012"
```

**JSON (PDF by URL or base64):**

```bash
curl -X POST http://localhost:8080/api/v1/receipts/verify \
  -H "Content-Type: application/json" \
  -d '{"fileUrl":"https://example.com/receipt.pdf","userId":"123456789","price":5000,"iin":"123456789012"}'
```

**Parameters:** `userId` (required), `price` (default 1000), `iin` (12 digits, recommended) /
`sellerName`, `useBalance` (default `true`), `maxAgeDays` (default 14), `maxOverpay` (optional).

**Response:**

```json
{ "status": "VALID", "message": "...", "checkNumber": "QR16138752204",
  "amount": 1000.50, "companyName": "ИП АЛИБЕКОВ", "paymentMethod": "Kaspi Gold" }
```

| `status` | Meaning |
|----------|---------|
| `VALID` | Accepted and registered |
| `DUPLICATE` | Receipt already used (`previousUserId` returned) |
| `BALANCE_TOPPED_UP` | Partial payment accepted (`balance`, `due` returned) |
| `REJECTED_UNDERPAY` / `REJECTED_OVERPAY` | Amount outside allowed range — re-submittable |
| `REJECTED_TOO_OLD` / `REJECTED_IIN_MISMATCH` / `REJECTED_SELLER_MISMATCH` / `REJECTED_AMOUNT_MISMATCH` | Permanent rejection |
| `RECEIPT_NOT_FOUND` | Kaspi has no record of the receipt |
| `UNREADABLE_PDF` | No Kaspi QR/URL found in the PDF |
| `TRANSIENT_KASPI_ERROR` | Retry-safe; wait `retryAfter` seconds |

Only `VALID`, `BALANCE_TOPPED_UP`, and `DUPLICATE` register the receipt; every other outcome
leaves it re-submittable.

## Configuration (env vars)

| Var | Default | Purpose |
|-----|---------|---------|
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | local Postgres | datasource |
| `KASPI_RECEIPT_BASE_URL` | `https://receipt.kaspi.kz` | Kaspi verification base URL |
| `SERVER_PORT` | `8080` | HTTP port |
