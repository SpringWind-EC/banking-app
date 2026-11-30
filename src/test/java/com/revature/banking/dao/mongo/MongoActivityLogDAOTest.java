package com.revature.banking.dao.mongo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.mongodb.client.model.Filters;
import com.revature.banking.MongoTestSupport;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.LogSearch;

/**
 * Tests MongoActivityLogDAO createAcctivityLog and searchLogs against the real MongoDB cluster
 * configured through mongodb-test.properties / MONGODB_URI. Each test writes logs under its own
 * random employee ID, which MongoTestSupport removes afterwards.
 */
public class MongoActivityLogDAOTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    private static MongoTestSupport mongo;

    private MongoActivityLogDAO dao;
    private long employeeId;
    private long accountId;
    private long customerId;

    @BeforeAll
    public static void connect() {
        mongo = new MongoTestSupport();
    }

    @AfterAll
    public static void disconnect() {
        mongo.close();
    }

    @BeforeEach
    public void setUp() {
        dao = new MongoActivityLogDAO(mongo.database());
        employeeId = mongo.newEmployeeId();
        accountId = mongo.newAccountId();
        customerId = mongo.newAccountId();
    }

    @AfterEach
    public void tearDown() {
        mongo.cleanUp();
    }

    private ActivityLog log(Action action, Long account, Long customer, Instant at, String details) {
        return new ActivityLog(employeeId, action, account, customer, at, details);
    }

    private String create(Action action, Instant at) {
        return dao.createAcctivityLog(log(action, accountId, null, at, "details"));
    }

    private Document stored(String hexId) {
        return mongo.activityLogs().find(Filters.eq("_id", new ObjectId(hexId))).first();
    }

    private LogSearch byEmployee() {
        return new LogSearch(employeeId, null, null, null, null, null);
    }

    private void assertRejected(ActivityLog invalid, String expectedMessage) {
        try {
            dao.createAcctivityLog(invalid);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals(expectedMessage, e.getMessage());
        }
        assertEquals(0, mongo.countLogs(employeeId));
    }

    // ---- createAcctivityLog ----

    @Test
    public void createReturnsHexObjectIdOfStoredDocument() {
        String id = dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW, "frozen"));

        assertNotNull(id);
        assertTrue(id.matches("[0-9a-f]{24}"));
        assertEquals("frozen", stored(id).getString("details"));
    }

    @Test
    public void createStoresAllFields() {
        String id = dao.createAcctivityLog(log(Action.WIRE_TRANSFERS, accountId, customerId, NOW, "wire 500"));

        Document doc = stored(id);
        assertEquals(Long.valueOf(employeeId), doc.getLong("employeeId"));
        assertEquals("WIRE_TRANSFERS", doc.getString("actionType"));
        assertEquals(Long.valueOf(accountId), doc.getLong("accountId"));
        assertEquals(Long.valueOf(customerId), doc.getLong("customerId"));
        assertEquals(java.util.Date.from(NOW), doc.getDate("occurredAt"));
        assertEquals("wire 500", doc.getString("details"));
    }

    @Test
    public void createOmitsCustomerIdWhenNull() {
        Document doc = stored(dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW, "d")));

        assertEquals(Set.of("_id", "employeeId", "actionType", "accountId", "occurredAt", "details"), doc.keySet());
    }

    @Test
    public void createOmitsAccountIdWhenNull() {
        Document doc = stored(dao.createAcctivityLog(
                log(Action.VIEWING_CUSTOMER_ACCOUNTS, null, customerId, NOW, "d")));

        assertEquals(Set.of("_id", "employeeId", "actionType", "customerId", "occurredAt", "details"), doc.keySet());
    }

    @Test
    public void createReturnsDistinctIdsForIdenticalLogs() {
        String first = create(Action.FREEZING, NOW);
        String second = create(Action.FREEZING, NOW);

        assertNotEquals(first, second);
        assertEquals(2, mongo.countLogs(employeeId));
    }

    @Test
    public void createStoresEveryActionType() {
        for (Action action : Action.values()) {
            assertEquals(action.name(), stored(create(action, NOW)).getString("actionType"));
        }
    }

    @Test
    public void createTruncatesOccurredAtToMilliseconds() {
        String id = create(Action.UNFREEZING, Instant.parse("2026-11-24T19:00:00.123456789Z"));

        assertEquals(java.util.Date.from(Instant.parse("2026-11-24T19:00:00.123Z")), stored(id).getDate("occurredAt"));
    }

    @Test
    public void createPreservesUnicodeAndSpecialCharactersInDetails() {
        String details = "  Caf\u00e9 \"quoted\" $set {'a': 1}\nline two \uD83D\uDE00  ";

        String id = dao.createAcctivityLog(log(Action.CREATING_NOTES, accountId, null, NOW, details));

        assertEquals(details, stored(id).getString("details"));
    }

    @Test
    public void createRejectsNullLog() {
        try {
            dao.createAcctivityLog(null);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals("Activity log is required", e.getMessage());
        }
    }

    @Test
    public void createRejectsMissingOrNonPositiveEmployeeId() {
        assertRejected(new ActivityLog(null, Action.FREEZING, accountId, null, NOW, "d"),
                "Employee ID must be positive");
        assertRejected(new ActivityLog(0L, Action.FREEZING, accountId, null, NOW, "d"),
                "Employee ID must be positive");
        assertRejected(new ActivityLog(-5L, Action.FREEZING, accountId, null, NOW, "d"),
                "Employee ID must be positive");
    }

    @Test
    public void createRejectsMissingActionType() {
        assertRejected(log(null, accountId, null, NOW, "d"), "Action type is required");
    }

    @Test
    public void createRejectsWhenNeitherAccountNorCustomerGiven() {
        assertRejected(log(Action.FREEZING, null, null, NOW, "d"), "An account ID or customer ID is required");
    }

    @Test
    public void createRejectsNonPositiveAccountId() {
        assertRejected(log(Action.FREEZING, 0L, null, NOW, "d"), "Account ID must be positive");
        assertRejected(log(Action.FREEZING, -1L, customerId, NOW, "d"), "Account ID must be positive");
    }

    @Test
    public void createRejectsNonPositiveCustomerId() {
        assertRejected(log(Action.FREEZING, null, 0L, NOW, "d"), "Customer ID must be positive");
        assertRejected(log(Action.FREEZING, accountId, -1L, NOW, "d"), "Customer ID must be positive");
    }

    @Test
    public void createRejectsMissingTimestamp() {
        assertRejected(log(Action.FREEZING, accountId, null, null, "d"), "Occurrence timestamp is required");
    }

    @Test
    public void createRejectsNullOrBlankDetails() {
        assertRejected(log(Action.FREEZING, accountId, null, NOW, null), "Activity log details are required");
        assertRejected(log(Action.FREEZING, accountId, null, NOW, "   "), "Activity log details are required");
    }

    // ---- searchLogs ----

    @Test
    public void searchByEmployeeReturnsEmptyListWhenNoLogs() {
        assertTrue(dao.searchLogs(byEmployee()).isEmpty());
    }

    @Test
    public void searchRoundTripsAllFields() {
        Instant at = NOW.minusSeconds(60);
        dao.createAcctivityLog(log(Action.WIRE_TRANSFERS, accountId, customerId, at, "wire 500"));

        List<ActivityLog> found = dao.searchLogs(byEmployee());

        assertEquals(1, found.size());
        ActivityLog result = found.get(0);
        assertEquals(Long.valueOf(employeeId), result.getEmployeeId());
        assertEquals(Action.WIRE_TRANSFERS, result.getActionType());
        assertEquals(Long.valueOf(accountId), result.getAccountId());
        assertEquals(Long.valueOf(customerId), result.getCustomerId());
        assertEquals(at, result.getOccurredAt());
        assertEquals("wire 500", result.getDetails());
    }

    @Test
    public void searchReturnsNullForMissingAccountOrCustomerId() {
        dao.createAcctivityLog(log(Action.VIEWING_CUSTOMER_ACCOUNTS, null, customerId, NOW, "d"));
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW.minusSeconds(1), "d"));

        List<ActivityLog> found = dao.searchLogs(byEmployee());

        assertNull(found.get(0).getAccountId());
        assertEquals(Long.valueOf(customerId), found.get(0).getCustomerId());
        assertEquals(Long.valueOf(accountId), found.get(1).getAccountId());
        assertNull(found.get(1).getCustomerId());
    }

    @Test
    public void searchReturnsNewestFirst() {
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW.minusSeconds(30), "middle"));
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW.minusSeconds(90), "oldest"));
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW, "newest"));

        List<String> details = dao.searchLogs(byEmployee()).stream().map(ActivityLog::getDetails).toList();

        assertEquals(List.of("newest", "middle", "oldest"), details);
    }

    @Test
    public void searchOnlyReturnsLogsOfRequestedEmployee() {
        long otherEmployee = mongo.newEmployeeId();
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW, "mine"));
        dao.createAcctivityLog(new ActivityLog(otherEmployee, Action.FREEZING, accountId, null, NOW, "theirs"));

        List<ActivityLog> found = dao.searchLogs(byEmployee());

        assertEquals(1, found.size());
        assertEquals("mine", found.get(0).getDetails());
    }

    @Test
    public void searchByActionTypeFiltersOnAction() {
        create(Action.FREEZING, NOW);
        create(Action.UNFREEZING, NOW.minusSeconds(1));
        create(Action.FREEZING, NOW.minusSeconds(2));

        List<ActivityLog> found = dao.searchLogs(new LogSearch(employeeId, Action.FREEZING, null, null, null, null));

        assertEquals(2, found.size());
        assertTrue(found.stream().allMatch(l -> l.getActionType() == Action.FREEZING));
    }

    @Test
    public void searchByAccountIdAndCustomerId() {
        long otherAccount = mongo.newAccountId();
        dao.createAcctivityLog(log(Action.FREEZING, accountId, customerId, NOW, "a-c"));
        dao.createAcctivityLog(log(Action.FREEZING, otherAccount, null, NOW.minusSeconds(1), "other-account"));
        dao.createAcctivityLog(log(Action.FREEZING, null, customerId, NOW.minusSeconds(2), "customer-only"));

        assertEquals(List.of("a-c"), dao.searchLogs(new LogSearch(employeeId, null, null, null, accountId, null))
                .stream().map(ActivityLog::getDetails).toList());
        assertEquals(List.of("a-c", "customer-only"),
                dao.searchLogs(new LogSearch(employeeId, null, null, null, null, customerId))
                        .stream().map(ActivityLog::getDetails).toList());
        assertEquals(List.of("a-c"),
                dao.searchLogs(new LogSearch(employeeId, null, null, null, accountId, customerId))
                        .stream().map(ActivityLog::getDetails).toList());
    }

    @Test
    public void searchTimeRangeIncludesFromAndExcludesTo() {
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW.minusSeconds(30), "before"));
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW.minusSeconds(20), "at-from"));
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW.minusSeconds(10), "inside"));
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW, "at-to"));

        List<String> details = dao.searchLogs(new LogSearch(employeeId, null,
                NOW.minusSeconds(20), NOW, null, null)).stream().map(ActivityLog::getDetails).toList();

        assertEquals(List.of("inside", "at-from"), details);
    }

    @Test
    public void searchWithOnlyFromOrOnlyToBound() {
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW.minusSeconds(20), "old"));
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW, "new"));

        assertEquals(List.of("new"), dao.searchLogs(new LogSearch(employeeId, null,
                NOW.minusSeconds(10), null, null, null)).stream().map(ActivityLog::getDetails).toList());
        assertEquals(List.of("old"), dao.searchLogs(new LogSearch(employeeId, null,
                null, NOW.minusSeconds(10), null, null)).stream().map(ActivityLog::getDetails).toList());
    }

    @Test
    public void searchCombinesAllFilters() {
        dao.createAcctivityLog(log(Action.WIRE_TRANSFERS, accountId, customerId, NOW.minusSeconds(5), "match"));
        dao.createAcctivityLog(log(Action.FREEZING, accountId, customerId, NOW.minusSeconds(5), "wrong action"));
        dao.createAcctivityLog(log(Action.WIRE_TRANSFERS, accountId, customerId, NOW.minusSeconds(500), "too old"));

        List<ActivityLog> found = dao.searchLogs(new LogSearch(employeeId, Action.WIRE_TRANSFERS,
                NOW.minusSeconds(60), NOW, accountId, customerId));

        assertEquals(1, found.size());
        assertEquals("match", found.get(0).getDetails());
    }

    @Test
    public void searchWithNoFiltersIncludesNewlyCreatedLogs() {
        String details = "unfiltered-" + employeeId;
        dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW, details));

        List<ActivityLog> found = dao.searchLogs(new LogSearch(null, null, null, null, null, null));

        assertTrue(found.stream().anyMatch(l -> details.equals(l.getDetails())));
    }

    @Test
    public void searchReturnsNoMatchesForUnknownAccount() {
        create(Action.FREEZING, NOW);

        assertTrue(dao.searchLogs(new LogSearch(employeeId, null, null, null, mongo.newAccountId(), null))
                .isEmpty());
    }

    @Test
    public void searchReturnsEveryLogWhenManyExist() {
        for (int i = 0; i < 150; i++) {
            dao.createAcctivityLog(log(Action.FREEZING, accountId, null, NOW.minusSeconds(i), "log " + i));
        }

        List<ActivityLog> found = dao.searchLogs(byEmployee());

        assertEquals(150, found.size());
        assertEquals("log 0", found.get(0).getDetails());
        assertEquals("log 149", found.get(149).getDetails());
    }
}
