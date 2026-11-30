package com.revature.banking;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import org.bson.Document;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Connects the integration tests to the MongoDB (Atlas) cluster named by MONGODB_URI.
 * The value is read from mongodb-test.properties in the project root first, then from the
 * MONGODB_URI environment variable. Notes created for the account IDs handed out by this class
 * are removed by {@link #cleanUp()}.
 */
public final class MongoTestSupport implements AutoCloseable {

    public static final String DATABASE_NAME = "banking_app_test";
    private static final String KEY = "MONGODB_URI";
    private static final Path PROPERTIES_FILE = Path.of("mongodb-test.properties");

    private final MongoClient client;
    private final MongoDatabase database;
    private final Set<Long> accountIds = new LinkedHashSet<>();
    private final Set<Long> employeeIds = new LinkedHashSet<>();

    public MongoTestSupport() {
        client = MongoClients.create(resolveUri());
        database = client.getDatabase(DATABASE_NAME);
        try {
            database.runCommand(new Document("ping", 1));
        } catch (RuntimeException e) {
            client.close();
            throw new IllegalStateException("Cannot reach MongoDB using " + KEY
                    + " (check the URI, database user and Atlas IP access list): " + e.getMessage(), e);
        }
    }

    private static String resolveUri() {
        String uri = null;
        if (Files.isRegularFile(PROPERTIES_FILE)) {
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(PROPERTIES_FILE)) {
                properties.load(reader);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read " + PROPERTIES_FILE, e);
            }
            uri = properties.getProperty(KEY);
        }
        if (uri == null || uri.isBlank()) {
            uri = System.getenv(KEY);
        }
        if (uri == null || uri.isBlank()) {
            throw new IllegalStateException(
                    "Set " + KEY + " in " + PROPERTIES_FILE + " (project root) or as an environment variable.");
        }
        return uri.trim();
    }

    public MongoDatabase database() {
        return database;
    }

    public MongoCollection<Document> accountNotes() {
        return database.getCollection("accountNotes");
    }

    /** A random account ID, registered for cleanup. */
    public long newAccountId() {
        return useAccountId(ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 9_000_000_000_000L));
    }

    /** Registers a specific account ID for cleanup and removes any leftovers for it first. */
    public long useAccountId(long accountId) {
        accountIds.add(accountId);
        accountNotes().deleteMany(Filters.eq("accountId", accountId));
        return accountId;
    }

    public long countNotes(long accountId) {
        return accountNotes().countDocuments(Filters.eq("accountId", accountId));
    }

    public MongoCollection<Document> activityLogs() {
        return database.getCollection("activityLogs");
    }

    /**
     * A random employee ID, registered for cleanup. Every activity log written by a test must use
     * an ID handed out here, since {@link #cleanUp()} removes logs by employee ID.
     */
    public long newEmployeeId() {
        long id = ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 9_000_000_000_000L);
        employeeIds.add(id);
        activityLogs().deleteMany(Filters.eq("employeeId", id));
        return id;
    }

    public long countLogs(long employeeId) {
        return activityLogs().countDocuments(Filters.eq("employeeId", employeeId));
    }

    public void cleanUp() {
        if (!accountIds.isEmpty()) {
            accountNotes().deleteMany(Filters.in("accountId", accountIds));
            // Creating a note also writes a CREATING_NOTES activity log for its account.
            activityLogs().deleteMany(Filters.and(Filters.in("accountId", accountIds),
                    Filters.eq("actionType", "CREATING_NOTES")));
            accountIds.clear();
        }
        if (!employeeIds.isEmpty()) {
            activityLogs().deleteMany(Filters.in("employeeId", employeeIds));
            employeeIds.clear();
        }
    }

    @Override
    public void close() {
        try {
            cleanUp();
        } finally {
            client.close();
        }
    }
}
