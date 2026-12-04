# Banking App

Banking App is a Java 21 command-line application for a simulated bank. Customers manage their own accounts, and employees handle bank-wide account operations and reviews. PostgreSQL stores balances and transaction history. MongoDB stores employee notes and activity logs.

## Features

| Role | What you can do |
| --- | --- |
| Customer | Register, sign in, open checking or savings accounts, view balances, deposit, withdraw, and send funds to another account in the app. Filter transaction history by type or date, update your profile or password, and close an active account with a zero balance. |
| Employee | Search for customers, view their accounts and transaction history, process wires between accounts in the app, freeze or unfreeze accounts, and list frozen accounts. Add notes or suspicious-activity flags, list accounts with open flags, and filter notes and activity logs. |

When an account is frozen, deposits can still be accepted, while withdrawals and outgoing transfers are blocked. Employees record a review outcome when unfreezing an account. A note tagged `resolved` clears an earlier suspicious-activity flag. A later suspicious-activity note reopens it. To correct a note, add a follow-up with the `correction` tag.

## Getting started

You need a JDK 21, Maven, a running PostgreSQL server with the `psql` command available, and either a running MongoDB server or a MongoDB Atlas cluster. Run the commands from the directory containing [pom.xml](pom.xml).

### 1. Set up PostgreSQL

Start your PostgreSQL server and create an empty development database. The commands below use a server on port 5432 and a PostgreSQL role named `postgres`. Replace the connection details if your setup differs.

**Run the schema script only against a fresh or disposable database.** It drops and recreates the entire `bankapp` schema, including any existing data.

```powershell
psql -h localhost -p 5432 -U postgres -d postgres -v ON_ERROR_STOP=1 -c "CREATE DATABASE banking_app;"
psql -h localhost -p 5432 -U postgres -d banking_app -v ON_ERROR_STOP=1 -f database/schema.sql
```

For a demo, load [database/seed.sql](database/seed.sql) once after creating the schema. It adds employees `jsmith` and `mgarcia`, customers `alice` and `bob`, and sample accounts and transactions.

```powershell
psql -h localhost -p 5432 -U postgres -d banking_app -v ON_ERROR_STOP=1 -f database/seed.sql
```

Create `sqldb.properties` beside `pom.xml` and fill in your PostgreSQL credentials.

```properties
CONNECTION_URL=jdbc:postgresql://localhost:5432/banking_app
CONNECTION_USERNAME=postgres
CONNECTION_PASSWORD=<your PostgreSQL password>
```

If the file is absent, the app can read `CONN_URL`, `CONN_NAME`, and `CONN_PASS` from the environment.

### 2. Set up MongoDB

Start your local MongoDB service and create `mongodb-test.properties` beside `pom.xml`. For a local server using the default port without authentication, use the following setting.

```properties
MONGODB_URI=mongodb://127.0.0.1:27017
```

For Atlas, add your IP to the project's access list, create a database user with read/write access to `banking_app`, and copy the **Java (Sync)** driver URI into the file. Fill in the database user's credentials and percent-encode any reserved characters in the password. [MongoDB Atlas connection guide](https://www.mongodb.com/docs/atlas/driver-connection/)

The console checks MongoDB connectivity and creates the collection indexes at startup. You can inspect the collections by connecting MongoDB Compass to the same deployment. [MongoDB Compass connection guide](https://www.mongodb.com/docs/compass/connect/)

Both properties files are Git-ignored. Keep your database credentials in those local files or in the PostgreSQL environment variables.

### 3. Run the console

```powershell
mvn compile exec:java
```

Choose **Register as a new customer** to create an app login, then sign in through **Customer login**. To try the employee features, use **Employee login** with a seeded staff account. The seed stores password hashes. If the demo password has not been provided, set one for a seeded employee in your local database using the steps below.

<details>
<summary>Set a local demo password for jsmith</summary>

After compiling, save this example as `DemoPasswordHash.java` in a temporary folder. It uses only the JDK and the project's compiled password hasher.

```java
import com.revature.banking.security.PasswordHasher;

public class DemoPasswordHash {
    public static void main(String[] args) {
        char[] password = System.console().readPassword("Local demo password: ");
        System.out.println(PasswordHasher.hash(new String(password)));
    }
}
```

From an interactive terminal in the project directory, run the file using its actual path. Enter a password used only for this local demo and copy the generated hash.

```powershell
java --class-path target/classes "C:\path\to\DemoPasswordHash.java"
```

Open `psql -h localhost -p 5432 -U postgres -d banking_app` and run this statement with the generated hash.

```sql
UPDATE bankapp.employees
SET password_hash = '<paste-generated-hash-here>'
WHERE username = 'jsmith';
```

Use `jsmith` and your chosen password in the employee login menu.

</details>

## Architecture and storage

The console starts at `com.revature.banking.App`. The `presentation` package handles menus and input. The `service` package handles authentication, permissions, validation, and banking rules. Services call DAO interfaces, with implementations in `dao.postgres` for JDBC operations and `dao.mongo` for MongoDB operations. The `model` package holds the shared domain objects, and `config` loads connection settings. Passwords are stored as salted PBKDF2 hashes. See the [project brief](P1_BankingApp.md) for the original requirements.

### PostgreSQL

PostgreSQL is the system of record for identities, accounts, balances, statuses, and transactions. Foreign keys connect related rows, and JDBC transactions keep balance changes and ledger entries together. A transfer records an outgoing and an incoming entry in the same database transaction. The full schema is in [database/schema.sql](database/schema.sql).

| Table | Stores |
| --- | --- |
| `bankapp.customers` | Customer login and profile information. One customer can own multiple accounts. |
| `bankapp.employees` | Employee login and profile information. Employee-initiated transaction rows reference the processing employee. |
| `bankapp.accounts` | Account type, balance, status, and the owning customer's ID. |
| `bankapp.transactions` | Account ID, movement type, amount, resulting balance, and optional counterparty account and employee IDs. |

### MongoDB

The `banking_app` database stores employee notes and audit events as documents. Tags support note filtering, and optional IDs let events refer to an account or customer as appropriate. The application uses numeric PostgreSQL IDs to link records across databases.

| Collection | Indexes |
| --- | --- |
| `accountNotes` | `tags` ascending, plus a compound index on `accountId` ascending and `createdAt` descending. |
| `activityLogs` | Compound index on `accountId` ascending and `occurredAt` descending. |

An example `accountNotes` document, shown without its generated `_id`. The `relatedTransactionId` field is optional.

```json
{
  "accountId": 1,
  "employeeId": 1,
  "text": "Reviewed the opening deposit.",
  "createdAt": { "$date": "2026-11-02T14:30:00Z" },
  "tags": ["review"],
  "relatedTransactionId": 1
}
```

An example `activityLogs` document for a customer-level event. Use **All activity logs** to find customer-level events that have no account ID.

```json
{
  "employeeId": 1,
  "actionType": "VIEWING_CUSTOMER_ACCOUNTS",
  "customerId": 1,
  "occurredAt": { "$date": "2026-11-02T14:25:00Z" },
  "details": "Viewed customer info >1"
}
```

### Cross-database consistency

Wires and changes to account status complete in PostgreSQL before the app attempts the associated MongoDB writes. If MongoDB reports a failure, the console shows the completed banking operation alongside a warning. If a note was saved and its audit write failed, the console reports the saved note ID. Check the transaction or status and the account's note history before taking further action. If a note is missing, recreate only the note and use the transaction or account ID to investigate any missing audit entries.

## Tests

```powershell
mvn test
```

The JUnit 5 and Mockito suite exercises service rules, input validation, console behavior, MongoDB DAO queries and document mapping, and failure handling. The tests use mocks or fakes for persistence and run without either database server. Maven writes results to `target/surefire-reports`.

## Known limitations

- Staff logins are provisioned in PostgreSQL. The console provides public registration for customers.
- The wire workflow accepts the reason and requester in one free-text field. PostgreSQL records the employee who processed the wire.
- PostgreSQL and MongoDB writes can succeed independently. Recovering a missing note or investigating a missing audit event is a manual step.
