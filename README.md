# kaspi_receipt_check

Self-contained Spring Boot service for **validating and parsing Kaspi Bank receipts**.

It handles the **two** kinds of receipt Kaspi produces, routing automatically by inspecting
the PDF:

### 1. Fiscal receipts (with a QR code)
Merchant/payment receipts carry a QR code linking to Kaspi's own verification service.

1. **Parse the PDF locally** (Apache PDFBox + ZXing) to extract `extTranId` + sale date from the QR/link.
2. **Verify against Kaspi directly** via `receipt.kaspi.kz` for the authoritative amount, seller and IIN/BIN.
3. Apply rules (min price, max overpay, max age, IIN/seller match), dedupe, balance, persist.

> `receipt.kaspi.kz` is undocumented and may return HTML or JSON — isolated behind
> `KaspiReceiptClient` + `KaspiReceiptResponseParser` (the calibration points for a real receipt).

### 2. P2P transfer receipts (image-only, no QR)
Person-to-person Kaspi Gold transfer receipts are a single flat **image** — no QR, no text
layer, and **no online Kaspi verification exists** for them. So verification is best-effort:

1. **OCR-extract** the fields (amount, receipt №, date, recipient, sender, source) with the
   **Claude vision API** (`TransferReceiptExtractor` → structured output).
2. **Tamper heuristics** (`TransferTamperInspector`): single page, Kaspi producer metadata,
   image present, no unexpected text layer. These raise suspicion for review — they do not
   cryptographically authenticate.
3. **Recipient check**: the transfer must have been sent to one of your configured account names.
4. Then the same shared `PaymentRegistrationService` (dedupe by receipt №, age, price/overpay,
   balance, persist) used by the fiscal path.

The two paths converge on `PaymentRegistrationService`; routing lives in `ReceiptVerificationService`.

## Tech stack

Java 17 · Spring Boot 3.3 · Spring MVC + WebClient · Spring Data JPA · PostgreSQL · Flyway ·
Apache PDFBox 3 · ZXing · Jsoup · Anthropic Java SDK (Claude vision) · Spring Security (API-key) ·
JUnit 5 + Mockito + MockWebServer.

## Build & test

This project targets **Java 17**. With a JDK 17 on `JAVA_HOME`:

```bash
mvn clean test          # compile + run all unit/slice tests
mvn -Dtest=ReceiptVerificationServiceTest test   # a single test class
mvn -Dtest=ReceiptVerificationServiceTest#acceptsValidReceipt test   # a single method
```

## Run locally

```bash
docker compose up -d db                 # start PostgreSQL (Flyway creates the schema on boot)
APP_API_KEYS=my-secret-key mvn spring-boot:run
```

Health check (no auth):

```bash
curl http://localhost:8080/actuator/health
```

## API

All `/api/**` endpoints require the `X-API-Key` header (configured via `APP_API_KEYS`).

### `POST /api/v1/receipts/verify`

Multipart (PDF upload):

```bash
curl -X POST http://localhost:8080/api/v1/receipts/verify \
  -H "X-API-Key: my-secret-key" \
  -F "file=@receipt.pdf" \
  -F "userId=123456789" \
  -F "price=5000" \
  -F "iin=123456789012"
```

JSON (PDF by URL or base64):

```bash
curl -X POST http://localhost:8080/api/v1/receipts/verify \
  -H "X-API-Key: my-secret-key" -H "Content-Type: application/json" \
  -d '{"fileUrl":"https://example.com/receipt.pdf","userId":"123456789","price":5000,"iin":"123456789012"}'
```

**Parameters:** `userId` (required), `price` (default 1000), `iin` (12 digits, recommended) /
`sellerName`, `useBalance` (default `true`), `maxAgeDays` (default 14), `maxOverpay` (optional).

**Response** (`status` is a stable enum; `null` fields omitted; `retryAfter` only on transient errors):

```json
{ "status": "VALID", "message": "...", "checkNumber": "KKM2031681",
  "amount": 1000.50, "companyName": "ИП АЛИБЕКОВ", "paymentMethod": "Kaspi Gold" }
```

| `status` | Meaning |
|----------|---------|
| `VALID` | Accepted and registered |
| `DUPLICATE` | Receipt already used (`previousUserId` returned) |
| `BALANCE_TOPPED_UP` | Partial payment accepted (`balance`, `due` returned) |
| `REJECTED_UNDERPAY` / `REJECTED_OVERPAY` | Amount outside `price` / `price + maxOverpay` — re-submittable |
| `REJECTED_TOO_OLD` / `REJECTED_IIN_MISMATCH` / `REJECTED_SELLER_MISMATCH` / `REJECTED_AMOUNT_MISMATCH` | Permanent rejection |
| `RECEIPT_NOT_FOUND` | Kaspi has no record of the receipt |
| `UNREADABLE_PDF` | Check number could not be extracted |
| `TRANSIENT_KASPI_ERROR` | Retry-safe; wait `retryAfter` seconds and retry (up to 3×) |

Only `VALID`, `BALANCE_TOPPED_UP` and `DUPLICATE` register the receipt; every other outcome
leaves it re-submittable.

## Configuration (env vars)

| Var | Default | Purpose |
|-----|---------|---------|
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | local Postgres | datasource |
| `APP_API_KEYS` | `local-dev-key` | comma-separated accepted `X-API-Key` values |
| `KASPI_RECEIPT_BASE_URL` | `https://receipt.kaspi.kz` | Kaspi verification base URL |
| `ANTHROPIC_API_KEY` | – | Claude API key, required for the transfer (OCR) path |
| `CLAUDE_MODEL` | `claude-opus-4-8` | Claude model for extraction (e.g. `claude-haiku-4-5` for lower cost) |
| `TRANSFER_ACCOUNT_NAMES` | – | comma-separated accepted recipient names for transfers |
| `SERVER_PORT` | `8080` | HTTP port |

## Known follow-ups

- **Calibrate `PdfReceiptParser` and `KaspiReceiptResponseParser` against a real Kaspi
  receipt PDF / live response** (the QR-URL format is handled; field selectors for the
  HTML/JSON response should be confirmed).
