# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this
repository.

## What this is

A Spring Boot 3.3 / Java 17 service that validates **Kaspi Bank fiscal receipts**. It is
self-contained (no external AI API required) and handles only **fiscal receipts** — PDFs that
contain a Kaspi QR code. See `README.md` for the product-level overview.

## Build, test, run

> **Build with JDK 17.** The only system JDK is 25, on which Mockito/ByteBuddy fails. A
> Temurin 17 is installed at `~/jdks/jdk-17.0.19+10`. Maven is at `/opt/homebrew/bin/mvn`.
> Prefix Maven commands with `JAVA_HOME`:

```bash
export JAVA_HOME=~/jdks/jdk-17.0.19+10/Contents/Home

mvn clean test                                   # compile + all tests
mvn -DskipTests compile                          # compile only
mvn -Dtest=PaymentRegistrationServiceTest test   # single test class
mvn spring-boot:run                              # run the app (needs Postgres, below)
```

Run the app end-to-end:

```bash
docker compose up -d db                          # local PostgreSQL; Flyway applies V1 on boot
mvn spring-boot:run
curl http://localhost:8080/actuator/health       # should return {"status":"UP"}
```

If port 5432 is already in use by a native Postgres, create the role and database manually:

```bash
psql -U $(whoami) -c "CREATE ROLE postgres WITH SUPERUSER LOGIN PASSWORD 'postgres';"
psql -U postgres -c "CREATE DATABASE kaspi_receipt;"
```

There is no separate lint step; rely on the compiler and tests.

## Architecture (the big picture)

The request flow is a **single-path pipeline**: parse PDF → call Kaspi → validate → register.
Reading these four classes explains the whole system:

- **`ReceiptVerificationService`** (`service/`) — entry point/facade. Calls `PdfReceiptParser`;
  if a Kaspi URL is found → fiscal path; otherwise → returns `UNREADABLE_PDF` immediately.

- **`FiscalReceiptVerifier`** — calls `KaspiReceiptClient` (WebClient → `receipt.kaspi.kz`)
  for authoritative amount/seller/IIN, does amount-consistency + seller checks, then hands off
  to registration.

- **`PaymentRegistrationService`** — shared terminal stage: dedupe by check number, age check,
  amount-vs-price (overpay/underpay/balance accumulation), and persistence.

- **`ReceiptValidator`** — stateless business-rule predicates (seller, age, overpay, amount
  consistency) used by the verifier and the registration service.

Cross-cutting:
- **Persistence rule (load-bearing):** only `VALID`, `BALANCE_TOPPED_UP`, and `DUPLICATE`
  register the receipt (write to the `receipt` table). Every other outcome leaves it
  re-submittable. This rule lives in `PaymentRegistrationService` and `VerificationStatus`.
- **`VerificationStatus`** (`web/dto/`) is the stable result enum the API always returns 200
  with a status (transient failures carry `retryAfter`).
- **No authentication:** all endpoints are open. `SecurityConfig` simply permits all requests.
- **External boundaries are interfaces** so they can be mocked/swapped: `KaspiReceiptClient`
  (+ `KaspiReceiptResponseParser` for the Nuxt HTML/JSON response).

## Kaspi URL formats

Kaspi produces two QR URL formats. The parser handles both:
- **New:** `https://receipt.kaspi.kz/web/fiscal?i={ФП}&f={ЗНМ}&s={amount}&t={timestamp}`
- **Old:** `https://receipt.kaspi.kz/web?extTranId={id}&sale_date={date}`

`PdfReceiptParser` extracts the full path after the domain as `kaspiPath` and the check number
from PDF text (`№ чека XYZ`) or URL params. `KaspiReceiptClientImpl` calls `URI.create(baseUrl
+ kaspiPath)` to avoid double-encoding.

## Kaspi response format

`receipt.kaspi.kz` returns a 302 redirect to the same URL, then an HTML page. The HTML is a
Nuxt SPA with all data in a `<script id="__NUXT_DATA__">` tag — a flat JSON array where object
fields are integer indices (references) into the same array. `KaspiReceiptResponseParser`
resolves these indices to extract `amount`, `title` (seller), and IIN/BIN.

## Conventions and gotchas

- **No Lombok** — plain Java records/entities (Lombok's processor is unreliable on JDK 25).
- **`receipt.kaspi.kz` is undocumented** — response format can change. The calibration points
  are `PdfReceiptParser` (URL regex and check-number extraction) and
  `KaspiReceiptResponseParser` (Nuxt data index resolution). Test against a real receipt when
  in doubt.
- **Tests** use synthetic PDFs built in code (`test/.../support/TestPdfFactory`) and OkHttp
  `MockWebServer` for the Kaspi client.
- **Never commit the real receipt PDFs** at repo root — they hold personal data and are
  gitignored (`/*.pdf`); build fixtures in code instead.

## Version control

Commit each completed unit of work with a clear message (end with the `Co-Authored-By: Claude
Sonnet 4.6` trailer) and push to `origin/main` — the private repo `Ad1let1/kaspi_receipt_check`.
