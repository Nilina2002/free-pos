# Free POS

**A fast, keyboard-first point-of-sale system for small retail shops: one Java app, no cloud, no subscription.**

Free POS runs on a single machine with an embedded database and is used from any browser on your network. It handles everyday selling (scanning, cash, card, receipts) and also covers jobs that free and low-cost POS tools often leave out: partial returns, split payments, shift reconciliation, a full stock audit trail, and a customer-facing display.

![Java](https://img.shields.io/badge/Java-20-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![H2](https://img.shields.io/badge/Database-H2%20(embedded)-1F5FA8)
![Frontend](https://img.shields.io/badge/Frontend-Vanilla%20JS%2C%20no%20build-F7DF1E?logo=javascript&logoColor=black)
![Tests](https://img.shields.io/badge/tests-10%20passing-22803A)
![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
[![Latest release](https://img.shields.io/github/v/release/Nilina2002/free-pos)](https://github.com/Nilina2002/free-pos/releases/latest)

![Register screen](docs/images/register.jpg)

---

## Contents

- [Highlights](#highlights)
- [Screenshots](#screenshots)
- [Quick start](#quick-start)
- [Using the register](#using-the-register)
- [Keyboard shortcuts](#keyboard-shortcuts)
- [Shifts and cash reconciliation](#shifts-and-cash-reconciliation)
- [Inventory](#inventory)
- [Configuration](#configuration)
- [Architecture](#architecture)
- [REST API](#rest-api)
- [Testing](#testing)
- [Data, backups and the H2 console](#data-backups-and-the-h2-console)
- [Limitations and roadmap](#limitations-and-roadmap)
- [Contributing](#contributing)

---

## Highlights

### Selling
| Feature | What it does |
|---|---|
| **Scan or search** | Barcode scanners work out of the box (they type the code and press Enter). Typing a name shows live matches you can pick with the arrow keys. |
| **Quantity multiplier** | Type `3*4791001` or `3*tea` to add three at once. |
| **Quick keys** | One-tap tiles for your best sellers over the last 30 days. They update themselves, so there is nothing to set up. |
| **Hold and recall** | Park a sale (`F4`) to serve the next customer, then resume it later (`F6`). |
| **Change guide** | Shows which notes and coins to hand back, e.g. *Give: 4 × 100 · 1 × 50 · 2 × 20*. |
| **Split payments** | Part card, part cash, with the change worked out on the cash portion. |
| **Percentage discounts** | Enter an amount, or press `%` to work it out from a percentage. |
| **Audible feedback** | A short beep on each scan and a low buzz on errors, so cashiers needn't watch the screen. It can be muted. |
| **Customer display** | Opens a second window for a customer-facing monitor that shows items, the total and the change as they happen. |

### After the sale
| Feature | What it does |
|---|---|
| **Partial returns** | Return some items from a receipt. Order-level discounts are shared out, so the refund matches what the customer actually paid. |
| **Voids** | Cancel a sale outright. Stock goes back automatically. |
| **Reprints** | Open any receipt by number or from the day's list. Printed receipts are sized for 80 mm thermal printers. |

### Back office
| Feature | What it does |
|---|---|
| **Shifts and Z-reports** | Open with a float, record pay-ins and pay-outs, then count the drawer note by note at close. The report shows expected cash, counted cash and over/short. |
| **Blind cash count** | The expected amount stays hidden until the count is entered, so it can't influence the count. |
| **Stock audit trail** | Every stock change is logged with type, reason, reference and running balance: opening, sale, void, return, delivery, adjustment. |
| **Receive and adjust** | Book deliveries and corrections, such as damage or a stock count. Adjustments require a reason. |
| **CSV import and export** | Bulk-load or update products from a spreadsheet. Rows are matched by barcode. |
| **Daily reports** | Gross, refunds, net, cash vs card, average sale, sales by hour and top products for any date. |
| **Low-stock filter** | One click lists active products at or below the low-stock threshold. |

---

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/images/sales-report.jpg" alt="Daily sales report"><br><sub><b>Sales:</b> daily totals, sales by hour, top products and the receipt list.</sub></td>
    <td width="50%"><img src="docs/images/shift.jpg" alt="Shift screen"><br><sub><b>Shift:</b> live takings, pay-ins/outs and a denomination counter for closing.</sub></td>
  </tr>
  <tr>
    <td><img src="docs/images/stock-history.jpg" alt="Stock history"><br><sub><b>Stock:</b> book deliveries and adjustments, with a complete movement history.</sub></td>
    <td><img src="docs/images/receipt.jpg" alt="Receipt"><br><sub><b>Receipt:</b> print, return items or void from one place.</sub></td>
  </tr>
  <tr>
    <td><img src="docs/images/products.jpg" alt="Products list"><br><sub><b>Products:</b> search, low-stock filter, CSV import/export.</sub></td>
    <td><img src="docs/images/customer-display.jpg" alt="Customer display"><br><sub><b>Customer display:</b> a second screen facing the customer.</sub></td>
  </tr>
</table>

---

## Quick start

### For shop owners: download and run (Windows)

1. Install **Java 21** (free) from [Adoptium](https://adoptium.net/temurin/releases/?version=21). Choose Windows, `.msi`, and turn on *Add to PATH* during setup.
2. Download **`free-pos-<version>-windows.zip`** from the [latest release](https://github.com/Nilina2002/free-pos/releases/latest).
3. Extract it to a folder you will keep, e.g. `C:\FreePOS`.
4. Double-click **`start.bat`**. The browser opens at `http://localhost:8090` once the server is ready. Keep the black window open while you work; close it to stop.

Your data is saved in the `data` folder next to `start.bat`. To upgrade, replace `free-pos.jar` and `start.bat` but keep `data`. On macOS or Linux, run `java -jar free-pos.jar` in the extracted folder.

> The launcher checks for Java, opens the browser for you, detects a copy that is already running, and turns the H2 database console off. Set the environment variable `FREEPOS_PORT` to use a port other than 8090.

### For developers: run from source

**Requirements:** JDK 20 or newer (the Gradle toolchain targets Java 20). Nothing else: Gradle comes with the wrapper, and the database is embedded.

```bash
cd backend
./gradlew bootRun          # Windows: gradlew.bat bootRun
```

Open **http://localhost:8090**. That's the whole setup.

### First steps
1. **Staff:** add your cashiers, then pick the current one in the top-right corner.
2. **Products:** add products one by one, or use **Import CSV** (see [CSV format](#csv-format)).
3. **Shift:** count the drawer and open a shift.
4. **Register:** start selling.

### Build a standalone jar or a release zip

```bash
cd backend
./gradlew bootJar       # -> build/libs/free-pos.jar
java -jar build/libs/free-pos.jar

./gradlew releaseZip    # -> build/distributions/free-pos-<version>-windows.zip
```

The jar creates its database in `./data/`, relative to the folder you start it from. The release zip bundles `free-pos.jar`, `start.bat` (from `packaging/windows/`), `READ-ME-FIRST.txt` and `LICENSE`. The version comes from `version` in `backend/build.gradle`.

---

## Using the register

1. **Add items** by scanning, typing a name, or tapping a quick key. Prefix a quantity with `*` to add several (`6*eggs`).
2. **Adjust** with the `−` / `+` buttons. With the search box empty, the `+`, `−` and `Del` keys change the item you added last.
3. **Discount** (optional): type an amount, or press `%`.
4. **Choose a payment method**:
   - **Cash:** enter the amount received or tap a quick-cash button. The change and a note-by-note guide appear.
   - **Card:** charged for the exact total.
   - **Split:** enter the card portion; the rest is due in cash.
5. **Pay** with `F9`, or press Enter in the cash box. The receipt opens, ready to print.

**Returns:** open the receipt (Sales → click the row, or type the receipt number), choose **Return items**, enter quantities, and pick cash or card as the refund method. You can return part of a sale more than once until everything has been returned.

---

## Keyboard shortcuts

| Key | Action |
|---|---|
| `F2` | Jump to the search / scan box (from any screen) |
| `F4` | Hold the current sale |
| `F6` | Recall a held sale |
| `F9` | Pay (moves to the cash box first if no amount has been entered) |
| `Esc` | Clear the sale (asks first) / close the search list |
| `↑` `↓` `Enter` | Pick from the search list |
| `+` / `-` | Change the quantity of the last item (search box empty) |
| `Del` | Remove the last item (search box empty) |
| `3*code` | Add three of a product |

---

## Shifts and cash reconciliation

A shift tracks the cash drawer from opening to close:

```
expected cash = opening float
              + cash sales (cash kept, after change)
              − cash refunds
              + pay-ins
              − pay-outs

over / short  = counted cash − expected cash
```

- **Pay in / pay out** records cash that moves outside of sales, e.g. topping up change or paying a supplier from the till.
- **Closing** uses a denomination counter (5,000 down to 1 by default) to total the drawer. The report shows the variance and can be printed as a Z-report.
- Selling without an open shift is allowed, but the register shows a reminder.

---

## Inventory

Stock is never changed silently. Each movement is stored with:

| Type | Created by |
|---|---|
| `INITIAL` | Creating a product with opening stock |
| `SALE` | Checkout (negative) |
| `VOID` | Voiding a sale (positive) |
| `RETURN` | Returning items (positive) |
| `RECEIVE` | Booking a delivery |
| `ADJUST` | A manual correction (a reason is required) or editing the stock figure on a product |

Stock cannot go below zero. Checkout locks the product rows, so two tills selling the last unit at the same moment cannot both succeed.

Products that already have sales can't be deleted, which keeps receipts and reports intact. Untick **Available for sale** to retire them instead.

### CSV format

The first row must be a header. Column names are matched loosely; for example `stock`, `qty` and `stockQuantity` all work.

```csv
name,barcode,price,stockQuantity,description,active
Ceylon Tea 100g,4791001,450.00,40,,true
"Rice, Basmati 5kg",4791004,2950.00,12,Imported,true
```

| Column | Required | Notes |
|---|---|---|
| `name` | yes | |
| `price` | yes | Thousands separators are stripped |
| `barcode` | no | If it matches an existing product, that product is **updated** |
| `stockQuantity` | no | Defaults to 0 |
| `description` | no | |
| `active` | no | `false`, `no`, `0` and `n` mean inactive |

Invalid rows are skipped and listed by row number. Valid rows are still imported. **Export CSV** produces the same format, so you can round-trip through a spreadsheet.

---

## Configuration

### Server: `backend/src/main/resources/application.properties`

| Property | Default | Purpose |
|---|---|---|
| `server.port` | `8090` | HTTP port |
| `spring.datasource.url` | `jdbc:h2:file:./data/freepos` | Database file location |
| `spring.jpa.hibernate.ddl-auto` | `update` | Creates and updates tables automatically |
| `spring.jpa.show-sql` | `true` | Logs SQL. Set to `false` for quieter logs |
| `spring.h2.console.enabled` | `true` | Database console at `/h2-console` |

Dates in reports use the **server's time zone**.

### Store: top of `frontend/app.js`

```js
const STORE = {
  name: 'FREE POS',                     // printed on receipts and the customer display
  address: '',                          // optional receipt line
  footer: 'Thank you. Please come again.',
  denominations: [5000, 2000, 1000, 500, 100, 50, 20, 10, 5, 2, 1], // change guide and cash counters
  lowStock: 5,                          // highlight and filter threshold
  quickKeys: 12                         // number of quick-key tiles
};
```

Amounts are shown without a currency symbol and formatted using the browser's locale.

---

## Architecture

```
Browser (index.html + app.js)  ──REST/JSON──▶  Spring Boot 4 (Java 20)  ──JPA──▶  H2 file database
customer.html  ◀──BroadcastChannel── register tab
```

| Layer | Technology |
|---|---|
| Backend | Spring Boot 4.2, Spring Web MVC, Spring Data JPA / Hibernate, Jakarta Validation, Lombok |
| Database | H2, embedded, stored in a file |
| Frontend | Plain HTML, CSS and JavaScript in `frontend/`. No framework, no npm, no dependencies |
| Tests | JUnit 5 with `@SpringBootTest` against an in-memory H2 |

### Design decisions
- **Money:** stored as `DECIMAL(12,2)` with `BigDecimal` on the server. The browser works in integer cents to avoid floating-point drift.
- **Snapshots:** each sale line stores the product name and price at the time of sale, so editing a product never changes old receipts.
- **Concurrency:** checkout, void and return take pessimistic row locks on the products they touch.
- **Refunds:** a refund is the line price × quantity × (total ÷ subtotal). The final return on a sale absorbs any rounding, so total refunds always equal the amount paid.
- **Errors:** every error returns one JSON shape (see [Errors](#errors)), and the UI shows the server's message as-is.

### How the frontend is served

The UI lives in `frontend/`, separate from the Java code, but there is still only **one server to run**:

| Situation | Where the UI comes from |
|---|---|
| Development (`gradlew bootRun`, or the IDE, with `backend/` as the working directory) | Straight from `../frontend/`. Save a file, refresh the browser, and the change is there with no rebuild. |
| Packaged jar (`gradlew bootJar`) | Gradle's `processResources` copies `frontend/` into the jar as `static/`, so the jar is self-contained and runs from anywhere. |

Both are set up in `backend/build.gradle` (the copy) and `spring.web.resources.static-locations` in `application.properties` (live files first, then the packaged copy). Because the UI and the API share one origin, no CORS setup is needed.

### Project structure

```
free-pos/
├── backend/
│   ├── build.gradle
│   ├── data/                         # H2 database file (created on first run)
│   └── src/
│       ├── main/java/com/freepos/v1/
│       │   ├── common/               # errors, paging, global exception handler
│       │   ├── model/Users.java      # staff entity
│       │   ├── user/                 # staff API
│       │   ├── product/              # products, search, CSV import
│       │   ├── stock/                # stock movements, receive/adjust
│       │   ├── sale/                 # checkout, returns, voids, daily summary
│       │   ├── shift/                # shifts, pay-ins/outs, Z-report
│       │   └── report/               # hourly sales, top products, quick keys
│       ├── main/resources/
│       │   └── application.properties
│       └── test/                     # service tests (in-memory DB)
├── frontend/                         # the web UI (served by the backend)
│   ├── index.html
│   ├── app.js
│   ├── style.css
│   └── customer.html                 # customer-facing display
├── packaging/                        # release launcher (start.bat) and quick-start notes
├── docs/images/                      # README screenshots
└── LICENSE                           # MIT
```

### Data model

```mermaid
erDiagram
    PRODUCT ||--o{ SALE_ITEM : "sold as"
    PRODUCT ||--o{ STOCK_MOVEMENT : "audited by"
    SALE ||--|{ SALE_ITEM : contains
    SALE ||--o{ SALE_RETURN : "returned via"
    SALE_RETURN ||--|{ SALE_RETURN_LINE : contains
    SALE_ITEM ||--o{ SALE_RETURN_LINE : "returned in"
    USERS ||--o{ SALE : "cashier of"
    USERS ||--o{ SHIFT : "opens / closes"
    SHIFT ||--o{ CASH_MOVEMENT : records

    PRODUCT {
        long id
        string name
        string barcode
        decimal price
        int stockQuantity
        bool active
    }
    SALE {
        long id
        decimal subtotal
        decimal discount
        decimal total
        string paymentMethod
        decimal cashAmount
        decimal cardAmount
        decimal refundedTotal
        string status
    }
    SALE_ITEM {
        long id
        string productName
        decimal unitPrice
        int quantity
        int returnedQuantity
    }
    SALE_RETURN {
        long id
        decimal amount
        string refundMethod
        string reason
    }
    STOCK_MOVEMENT {
        long id
        string type
        int quantityChange
        int balanceAfter
        string reason
        string reference
    }
    SHIFT {
        long id
        decimal openingFloat
        decimal expectedCash
        decimal countedCash
        string status
    }
    CASH_MOVEMENT {
        long id
        string type
        decimal amount
        string reason
    }
```

---

## REST API

Base URL: `http://localhost:8090/api`. All bodies are JSON.

### Products
| Method | Path | Description |
|---|---|---|
| `GET` | `/products?search=&lowStock=&threshold=5&page=0&size=50` | Paged list, sorted by name |
| `GET` | `/products/all` | Every product (used by CSV export) |
| `GET` | `/products/lookup?q=` | Active products matching a name or exact barcode (max 25) |
| `GET` | `/products/{id}` | One product |
| `GET` | `/products/barcode/{code}` | Find by barcode |
| `POST` | `/products` | Create |
| `PUT` | `/products/{id}` | Update |
| `DELETE` | `/products/{id}` | Delete (refused if the product has sales) |
| `POST` | `/products/import` | Upsert an array of products (max 5,000) |
| `GET` | `/products/{id}/stock?limit=100` | Stock movement history |
| `POST` | `/products/{id}/stock` | `{ "type": "RECEIVE" \| "ADJUST", "quantity": 12, "reason": "..." }` |

### Sales
| Method | Path | Description |
|---|---|---|
| `POST` | `/sales` | Checkout |
| `GET` | `/sales?date=YYYY-MM-DD` | Sales for a day (default: today) |
| `GET` | `/sales/summary?date=` | Totals for a day |
| `GET` | `/sales/{id}` | Full sale with lines and returns |
| `POST` | `/sales/{id}/returns` | Return items |
| `POST` | `/sales/{id}/void` | Void (refused if the sale has returns) |

```jsonc
// POST /api/sales: split payment
{
  "items": [ { "productId": 4, "quantity": 1 }, { "productId": 7, "quantity": 2 } ],
  "discount": 50.00,
  "paymentMethod": "SPLIT",      // CASH | CARD | SPLIT
  "cardAmount": 2000.00,         // SPLIT only
  "amountTendered": 3000.00,     // cash handed over (CASH and SPLIT)
  "cashierId": 1                 // optional
}

// POST /api/sales/12/returns
{
  "lines": [ { "itemId": 31, "quantity": 1 } ],
  "refundMethod": "CASH",        // optional: defaults to CARD for card sales, otherwise CASH
  "reason": "Damaged"
}
```

### Shifts
| Method | Path | Description |
|---|---|---|
| `GET` | `/shifts/current` | The open shift with live figures, or `204` if none |
| `GET` | `/shifts?limit=20` | Recent shifts |
| `GET` | `/shifts/{id}` | Shift report |
| `POST` | `/shifts/open` | `{ "openingFloat": 5000, "cashierId": 1 }` |
| `POST` | `/shifts/current/cash` | `{ "type": "PAY_IN" \| "PAY_OUT", "amount": 400, "reason": "..." }` |
| `POST` | `/shifts/current/close` | `{ "countedCash": 6600, "note": "...", "cashierId": 1 }` |

### Reports
| Method | Path | Description |
|---|---|---|
| `GET` | `/reports/hourly?date=` | 24 hourly buckets: sale count and total |
| `GET` | `/reports/top-products?date=&days=&limit=10` | Best sellers by units, net of returns |
| `GET` | `/reports/quick-pick?limit=12` | Products for the quick-key grid |

### Staff
| Method | Path | Description |
|---|---|---|
| `GET` | `/users` | List |
| `POST` | `/users` | `{ "name": "Kamal", "role": "CASHIER" \| "MANAGER" \| "ADMIN" }` |
| `PUT` | `/users/{id}` | Update |
| `DELETE` | `/users/{id}` | Delete |

### Errors

Every error has the same shape:

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Not enough stock for Fresh Milk 1L (available: 3, requested: 5)",
  "fieldErrors": {},
  "timestamp": "2026-12-08T09:21:45.504Z"
}
```

| Status | When |
|---|---|
| `400` | Validation failed (`fieldErrors` names each bad field) or malformed JSON |
| `404` | The record doesn't exist |
| `409` | A business rule was broken, e.g. not enough stock, short cash, already voided |

---

## Testing

```bash
cd backend
./gradlew test
```

The tests run against an **in-memory** database (`src/test/resources/application.properties`), so they never touch `data/freepos`. They cover:

- cash, card and split checkout, change calculation and duplicate-line merging
- oversell and short-cash rejection, with stock left untouched
- partial returns with a shared-out discount, plus exact full-refund rounding
- void rules and their effect on stock and summaries
- stock receive and adjust validation, and the movement log
- shift cash reconciliation (float, sales, refunds, pay-ins/outs, variance)
- CSV upsert by barcode and the delete-protection rules

---

## Data, backups and the H2 console

- All data lives in **`backend/data/freepos.mv.db`** (relative to the folder the app starts in).
- **To back up**, stop the app and copy that file. Restore by copying it back.
- The **H2 console** at `http://localhost:8090/h2-console` (JDBC URL `jdbc:h2:file:./data/freepos`, user `sa`, empty password) lets you inspect or fix data directly.

> **Security note:** there is no login yet, and the H2 console is enabled. Run Free POS only on a trusted network. Set `spring.h2.console.enabled=false` if the till is reachable by others.

---

## Limitations and roadmap

**Current limitations**
- No authentication or per-role permissions. Anyone with the URL can void, refund or close shifts.
- One shift at a time, meaning a single till per installation.
- Held sales are stored in the browser (`localStorage`), so they don't move between devices.
- One currency, and no tax/VAT breakdown.

**Planned**
- [ ] PIN login with manager approval for voids, refunds and large discounts
- [ ] Tax rates per product and tax totals on receipts
- [ ] Multiple tills with one shift per till
- [ ] Customer accounts and loyalty points
- [ ] Offline queueing when the server can't be reached
- [ ] Purchase orders and supplier management

---

## Contributing

1. Fork the repository and create a feature branch.
2. Keep the UI dependency-free. New screens go in `frontend/` as plain HTML, CSS and JS.
3. Put business rules in the service layer and throw `BusinessRuleException` with a message a cashier can understand. It is shown to them as-is.
4. Add or extend tests under `backend/src/test`, and run `./gradlew test` before opening a pull request.

---

## License

Released under the [MIT License](LICENSE). You may use, copy, modify and distribute it, including in commercial shops, as long as the copyright notice is kept.
