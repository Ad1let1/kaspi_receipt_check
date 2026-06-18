# Documentation — Beginner's Guide

This guide is for people who are **completely new** to this project (and maybe new to Java
projects in general). It walks you through installing the tools, running the service, and
testing it — step by step. Copy/paste the commands as you go.

If you only want a quick technical summary, read `README.md` instead. If you are an AI agent,
read `CLAUDE.md`.

---

## 1. What does this project do?

It checks **Kaspi Bank receipts** (the PDF you get after a payment or a money transfer) and
tells you whether they are valid, how much was paid, who sent it, and when — and it remembers
which receipts have already been used (so the same receipt can't be counted twice).

It understands two kinds of Kaspi receipt:

1. **Payment / fiscal receipts** — these have a **QR code**. The service reads the QR and asks
   Kaspi to confirm the details.
2. **Transfer receipts** (money sent person-to-person via Kaspi Gold) — these are just a
   picture with **no QR code**. The service uses **Claude AI (vision)** to read the picture and
   extract the details, then runs anti-fraud checks.

You talk to the service over HTTP (a small web API). You send it a PDF, it sends back a JSON
answer.

---

## 2. Install the tools you need

You need four things. On a Mac, the easiest way is [Homebrew](https://brew.sh).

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
curl -sL -o jdk17.tar.gz "https://api.adoptium.net/v3/binary/latest/17/ga/mac/$(uname -m | sed s/x86_64/x64/ )/jdk/hotspot/normal/eclipse?project=jdk"
tar -xzf jdk17.tar.gz
ls            # note the folder name, e.g. jdk-17.0.19+10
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

### d) A Claude API key (only needed for transfer receipts)

The transfer-receipt feature uses Claude AI. Get an API key from
<https://console.anthropic.com> (Settings → API Keys). It looks like `sk-ant-...`.

> You can run and test the **payment/fiscal** path and all the unit tests **without** a key.
> You only need the key to actually process a real **transfer** receipt.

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

This needs **no database** and **no API key** — a great first check that everything is set up.

```bash
mvn clean test
```

You should see a lot of output ending with:

```
BUILD SUCCESS
```

and a line like `Tests run: 72, Failures: 0, Errors: 0`.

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

**Step 2 — start the service.** Pick API keys and (optionally) your Claude key and account name:

```bash
export JAVA_HOME=~/jdks/jdk-17.0.19+10/Contents/Home

APP_API_KEYS=my-secret-key \
ANTHROPIC_API_KEY=sk-ant-your-key \
TRANSFER_ACCOUNT_NAMES="Your Name" \
mvn spring-boot:run
```

- `APP_API_KEYS` — a password you make up; callers must send it in the `X-API-Key` header.
- `ANTHROPIC_API_KEY` — your Claude key (omit it if you only test payment receipts).
- `TRANSFER_ACCOUNT_NAMES` — the name money should be transferred **to** (yours). The service
  rejects transfers sent to anyone else. Omit it to skip this check.

When you see `Started ReceiptCheckApplication`, it's running. Leave this terminal open.

**Step 3 — check it's alive** (in a new terminal):

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

**To stop:** press `Ctrl+C` in the service terminal, then `docker compose down` to stop the
database.

---

## 7. Test it with a real receipt

Open a **new** terminal (leave the service running). Put a receipt PDF somewhere you can reach,
e.g. `~/Desktop/receipt.pdf`.

### Upload a receipt file

```bash
curl -X POST http://localhost:8080/api/v1/receipts/verify \
  -H "X-API-Key: my-secret-key" \
  -F "file=@/Users/you/Desktop/receipt.pdf" \
  -F "userId=customer-1" \
  -F "price=1000"
```

- `file` — the path to your PDF (the `@` is required).
- `userId` — any identifier for the customer/payer.
- `price` — the minimum amount you expect, in tenge.

### What the answer means

You get back JSON with a `status`. The important ones:

| `status` | Meaning |
|----------|---------|
| `VALID` | Good receipt, accepted and saved. |
| `DUPLICATE` | This receipt was already used before. |
| `BALANCE_TOPPED_UP` | Partial payment — `due` tells you how much is still owed. |
| `REJECTED_UNDERPAY` / `REJECTED_OVERPAY` | Amount too low / too high. |
| `REJECTED_TOO_OLD` | Receipt older than allowed (default 14 days). |
| `REJECTED_RECIPIENT_MISMATCH` | (Transfers) money wasn't sent to your account name. |
| `REJECTED_TAMPER_SUSPECTED` | (Transfers) the PDF looks edited/suspicious. |
| `RECEIPT_NOT_FOUND` | Kaspi has no record of this receipt. |
| `UNREADABLE_PDF` | Couldn't read the receipt. |
| `TRANSIENT_KASPI_ERROR` / `TRANSIENT_EXTRACTION_ERROR` | Temporary problem — wait a few seconds and try again. |

**Try sending the same receipt twice:** the first time you should get `VALID`, the second time
`DUPLICATE`. That proves the "can't reuse a receipt" protection works.

### Optional parameters

Add any of these `-F "name=value"` fields:

- `iin=123456789012` — the seller's 12-digit IIN/BIN (most reliable check for payment receipts).
- `sellerName=ИП ALIBEKOV` — seller name (used if you don't pass `iin`).
- `maxAgeDays=30` — how old a receipt may be.
- `maxOverpay=500` — how much over `price` is allowed.
- `useBalance=false` — turn off partial-payment accumulation.

### Forgot the API key?

If you call without `-H "X-API-Key: my-secret-key"` you'll get **401 Unauthorized** — that's
expected; add the header.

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
APP_API_KEYS=my-secret-key mvn spring-boot:run

# health check
curl http://localhost:8080/actuator/health
```

---

## 9. Troubleshooting

| Problem | Fix |
|---|---|
| `BUILD FAILURE` mentioning `class file major version` or Mockito/ByteBuddy | You're building with a Java newer than 17. Set `JAVA_HOME` to a Java 17 (step 4), then re-run. |
| `mvn: command not found` | Install Maven (`brew install maven`). |
| `Cannot connect` / database errors when starting the service | Start the database first: `docker compose up -d db`. Make sure Docker Desktop is running. |
| `Port 8080 ... already in use` | Something else uses 8080. Run with another port: `SERVER_PORT=8090 mvn spring-boot:run`. |
| Transfer receipt returns `TRANSIENT_EXTRACTION_ERROR` | Check `ANTHROPIC_API_KEY` is set and valid, and that you have internet. |
| `401 Unauthorized` | Add the header `-H "X-API-Key: my-secret-key"` (matching your `APP_API_KEYS`). |
| First Docker / first Maven command is very slow | Normal — it's downloading. It's fast afterwards. |

---

## 10. Where to look next

- `README.md` — concise technical overview and the full API/config reference.
- `CLAUDE.md` — architecture map (the 5 classes that explain the system) and build gotchas.
- `src/main/java/kz/receiptcheck/` — the source code, grouped by `web/`, `service/`, `client/`,
  `parser/`, `domain/`, `repository/`, `config/`, `security/`.
- `src/test/java/kz/receiptcheck/` — the tests (good examples of how each piece behaves).
