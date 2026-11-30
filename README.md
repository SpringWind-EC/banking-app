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

From the repository root, with `MONGODB_URI` saved in `mongodb-test.properties`, run the console.

```powershell
mvn -q compile exec:java
```

Choose **1. Create account note**. Enter positive account and employee IDs, the note text, and one or more comma-separated tags. Leave the related transaction ID blank if there is none. The console prints the note ID after saving. Use test IDs and text. The app writes to the `banking_app` MongoDB database, so the configured MongoDB user needs write access there.

### Run the MongoDB integration tests

From the repository root, run:

```powershell
mvn test
```

These tests write and remove temporary notes in `banking_app_test`. When the run finishes, a results table is printed and saved to `target/test-report.txt`.

### Inspect or initialize the database with Compass

1. In Compass, select **Add New Connection**. For local MongoDB, use `mongodb://127.0.0.1:27017` or the URI for your local configuration. For Atlas, use the URI from **Connect → Compass**, with your database user credentials filled in. Click **Connect**. Use the same MongoDB deployment for Compass and Java. [Connect MongoDB Compass](https://www.mongodb.com/docs/compass/connect/)

