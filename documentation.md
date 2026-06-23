# Documentation — Beginner's Guide

This guide is for people who are **completely new** to this project (and maybe new to Java
projects in general). It walks you through installing the tools, running the service, and
testing it — step by step.

If you only want a quick technical summary, read `README.md` instead. If you are an AI agent,
read `CLAUDE.md`.

---

## 1. What does this project do?

It checks **Kaspi Bank fiscal receipts** (the PDF you get after a payment at a shop or
terminal) and tells you whether they are valid, how much was paid, who the seller is, and
when — and it remembers which receipts have already been used so the same receipt cannot be
counted twice.

It only works with **fiscal receipts that have a QR code**. The service scans the QR, calls
Kaspi's own verification service to confirm the details, then runs anti-fraud rules.

You talk to the service over HTTP. You send it a PDF, it sends back a JSON answer.

> **P2P transfer receipts** (person-to-person Kaspi Gold transfers) are not supported — they
> have no QR code and no online verification exists for them.

---

## 2. Install the tools you need

You need three things. On a Mac, the easiest way is [Homebrew](https://brew.sh).

### a) Java 17 (required — see the warning)

> ⚠️ **Important:** this project must be built with **Java 17**, not a newer version. A newer
> Java (like 25) makes the tests crash. If you already have a newer Java, that's fine — just
> point this project at a Java 17 (shown below).

Check what you have:

```bash
java -version
```

If it does not say `17`, install Java 17. Two options:

**Option A — download a folder (no admin needed):**

```bash
mkdir -p ~/jdks && cd ~/jdks
curl -sL -o jdk17.tar.gz "https://api.adoptium.net/v3/binary/latest/17/ga/mac/$(uname -m | sed s/x86_64/x64/)/jdk/hotspot/normal/eclipse?project=jdk"
tar -xzf jdk17.tar.gz
ls    # note the folder name, e.g. jdk-17.0.19+10
```

You will use it by setting `JAVA_HOME` (see step 4). For example:

```bash
export JAVA_HOME=~/jdks/jdk-17.0.19+10/Contents/Home
```

**Option B — Homebrew:**

```bash
brew install --cask temurin@17
```

### b) Maven (builds and runs the project)

```bash
brew install maven
mvn -version    # should print a version
```

### c) Docker (runs the database)

Install **Docker Desktop** from <https://www.docker.com/products/docker-desktop/> and start it
(you should see the whale icon in your menu bar). Check:

```bash
docker --version
```

---

## 3. Get the code

If you don't already have the folder:

```bash
git clone https://github.com/Ad1let1/kaspi_receipt_check.git
cd kaspi_receipt_check
```

If you already have it, just open a terminal inside the project folder.

---

## 4. Set Java 17 for your terminal

Do this once per terminal window before running Maven (adjust the folder name to what you
installed):

```bash
export JAVA_HOME=~/jdks/jdk-17.0.19+10/Contents/Home
java -version    # should now say 17
```

(If you used Homebrew Option B, run `export JAVA_HOME=$(/usr/libexec/java_home -v 17)` instead.)

---

## 5. Run the automated tests (easiest way to confirm it works)

This needs **no database** and **no API keys** — a great first check that everything is set up.

```bash
mvn clean test
```

You should see a lot of output ending with:

```
BUILD SUCCESS
```

and a line like `Tests run: 57, Failures: 0, Errors: 0`.

If you see `BUILD FAILURE`, jump to **Troubleshooting** at the bottom.

### Running just one test

```bash
# one test class
mvn -Dtest=PaymentRegistrationServiceTest test

# one specific test method
mvn -Dtest=PaymentRegistrationServiceTest#registersValidReceipt test
```

---

## 6. Run the actual service

The service needs a PostgreSQL database. Docker gives you one with a single command.

**Step 1 — start the database:**

```bash
docker compose up -d db
```

(The first time, Docker downloads PostgreSQL — this can take a minute.)

**Step 2 — start the service:**

```bash
export JAVA_HOME=~/jdks/jdk-17.0.19+10/Contents/Home
mvn spring-boot:run
```

When you see `Started ReceiptCheckApplication`, it's running. Leave this terminal open.

**Step 3 — check it's alive** (in a new terminal):

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

**To stop:** press `Ctrl+C` in the service terminal, then `docker compose down` to stop the database.

---

## 7. Test it with a real receipt

### Option A — Web interface (easiest)

Open **http://localhost:8080** in your browser. You will see a form:
1. Drag and drop your PDF receipt (or click to choose a file)
2. Enter a **User ID** (any value, e.g. `user-1`)
3. Optionally enter the expected **amount** in tenge
4. The result appears automatically

### Option B — curl from the terminal

```bash
curl -X POST http://localhost:8080/api/v1/receipts/verify \
  -F "file=@/path/to/receipt.pdf" \
  -F "userId=customer-1" \
  -F "price=1000"
```

Replace `/path/to/receipt.pdf` with the actual path to your PDF. `price` is the minimum
amount you expect (default 1000 ₸).

### What the answer means

You get back JSON with a `status`. The important ones:

| `status` | Meaning |
|----------|---------|
| `VALID` | Good receipt, accepted and saved. |
| `DUPLICATE` | This receipt was already used before. |
| `BALANCE_TOPPED_UP` | Partial payment — `due` tells you how much is still owed. |
| `REJECTED_UNDERPAY` / `REJECTED_OVERPAY` | Amount too low / too high. |
| `REJECTED_TOO_OLD` | Receipt older than allowed (default 14 days). |
| `REJECTED_IIN_MISMATCH` / `REJECTED_SELLER_MISMATCH` | Wrong seller. |
| `RECEIPT_NOT_FOUND` | Kaspi has no record of this receipt. |
| `UNREADABLE_PDF` | No QR code found — only fiscal receipts (from shops/terminals) are supported. |
| `TRANSIENT_KASPI_ERROR` | Temporary problem — wait a few seconds and try again. |

**Try sending the same receipt twice:** the first time you get `VALID`, the second time
`DUPLICATE`. That proves the "can't reuse a receipt" protection works.

### Optional parameters

Add any of these `-F "name=value"` fields when using curl:

- `iin=123456789012` — the seller's 12-digit IIN/BIN (most reliable check).
- `sellerName=ИП ALIBEK` — seller name (used if you don't pass `iin`).
- `maxAgeDays=30` — how old a receipt may be (default 14).
- `maxOverpay=500` — how much over `price` is allowed.
- `useBalance=false` — turn off partial-payment accumulation.

---

## 8. Quick reference of commands

```bash
# set Java 17 (every new terminal)
export JAVA_HOME=~/jdks/jdk-17.0.19+10/Contents/Home

# tests
mvn clean test
mvn -Dtest=SomeTest#someMethod test

# database
docker compose up -d db      # start
docker compose down          # stop

# run the service
mvn spring-boot:run

# health check
curl http://localhost:8080/actuator/health

# send a receipt
curl -X POST http://localhost:8080/api/v1/receipts/verify \
  -F "file=@receipt.pdf" -F "userId=user-1"
```

---

## 9. Troubleshooting

| Problem | Fix |
|---|---|
| `BUILD FAILURE` mentioning `class file major version` or Mockito/ByteBuddy | You're building with a Java newer than 17. Set `JAVA_HOME` to Java 17 (step 4), then re-run. |
| `mvn: command not found` | Install Maven: `brew install maven`. |
| `Cannot connect` / database errors when starting the service | Start the database first: `docker compose up -d db`. Make sure Docker Desktop is running. |
| `Port 5432 ... already in use` | Another PostgreSQL is running locally. It's fine — the app will connect to it. If it fails with "role postgres does not exist", run: `psql -U $(whoami) -c "CREATE ROLE postgres WITH SUPERUSER LOGIN PASSWORD 'postgres';"` and `psql -U postgres -c "CREATE DATABASE kaspi_receipt;"` |
| `Port 8080 ... already in use` | Something else uses 8080. Run with: `SERVER_PORT=8090 mvn spring-boot:run`. |
| `UNREADABLE_PDF` for your receipt | The receipt has no QR code. Only fiscal receipts (from shops/terminals) are supported — not P2P transfers. |
| First Docker / first Maven command is very slow | Normal — it's downloading dependencies. It's fast afterwards. |

---

## 10. Where to look next

- `README.md` — concise technical overview and the full API/config reference.
- `CLAUDE.md` — architecture map and build gotchas (for developers and AI agents).
- `src/main/java/kz/receiptcheck/` — the source code, grouped by `web/`, `service/`, `client/`,
  `parser/`, `domain/`, `repository/`, `config/`.
- `src/test/java/kz/receiptcheck/` — the tests (good examples of how each piece behaves).
