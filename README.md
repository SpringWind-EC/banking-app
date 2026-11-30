# Banking App

## MongoDB setup

MongoDB stores employee account notes and activity logs. PostgreSQL stores core banking data, including balances and transactions. Use a local MongoDB server or a hosted MongoDB Atlas cluster. The integration tests use the MongoDB driver declared in `pom.xml`.

You'll need Java 21 and Maven. Run the integration tests from the repository root, which contains `pom.xml`. MongoDB Compass is optional and lets you browse the same database from a desktop app.


### Option A — Use a hosted MongoDB Atlas cluster

1. Sign in to Atlas and open or create a project. On the **Clusters** page, select **Create** and choose the **Free (`M0`)** tier if you need a new cluster. Wait for the cluster to become available. [Deploy a free cluster](https://www.mongodb.com/docs/atlas/tutorial/deploy-free-tier-cluster/)
2. Create a database user with read/write access to `banking_app_test`. Add your current IP address to the project's IP access list. Atlas uses this separate database user to authenticate client connections. [Atlas connection prerequisites](https://www.mongodb.com/docs/atlas/driver-connection/)
3. On the cluster, choose **Connect → Drivers → Java (Sync)** and copy the URI that starts with `mongodb+srv://`. Replace any username placeholder with your database username and replace the entire `<db_password>` placeholder, including the angle brackets, with the database user's password. Keep the URI options supplied by Atlas. If the password contains a reserved character, percent-encode it in the URI. For example, use `%40` for an `@` inside the password and keep the `@` before the cluster hostname. [Atlas connection string formatting](https://www.mongodb.com/docs/atlas/troubleshoot-connection/)

### Save the URI for this project

Create `mongodb-test.properties` next to `pom.xml` and put the full URI after `MONGODB_URI=` on one line, without quotes. For a local server with default settings, the file can contain:

```properties
MONGODB_URI=mongodb://127.0.0.1:27017
```

Git ignores this file. The integration tests use its value first and fall back to the `MONGODB_URI` environment variable when the file or value is missing.

### Try creating an account note

Before running the console, configure `MONGODB_URI` as above and point `sqldb.properties` at the PostgreSQL database using `CONNECTION_URL`, `CONNECTION_USERNAME`, and `CONNECTION_PASSWORD`. You can also use the `CONN_URL`, `CONN_NAME`, and `CONN_PASS` environment variables if the file is absent. The PostgreSQL database needs the schema from `database/schema.sql` and an employee login.

Run the console from the repository root.

```powershell
mvn -q compile exec:java
```

Choose **Employee login**, then **Create an account note or flag**. Enter an existing account ID, the note text, and one or more comma-separated tags. Use `suspicious-activity` to flag the account. If you enter a related transaction ID, it must belong to the account. The signed-in employee is recorded as the author. The app writes notes and activity logs to the `banking_app` MongoDB database, so the configured MongoDB user needs read and write access there.

Choose **List accounts with open flags** to see the current PostgreSQL account records for open suspicious-activity flags.

### Run the MongoDB integration tests

From the repository root, run:

```powershell
mvn test
```

These tests write and remove temporary notes in `banking_app_test`. When the run finishes, a results table is printed and saved to `target/test-report.txt`.

### Inspect or initialize the database with Compass

1. In Compass, select **Add New Connection**. For local MongoDB, use `mongodb://127.0.0.1:27017` or the URI for your local configuration. For Atlas, use the URI from **Connect → Compass**, with your database user credentials filled in. Click **Connect**. Use the same MongoDB deployment for Compass and Java. [Connect MongoDB Compass](https://www.mongodb.com/docs/compass/connect/)

