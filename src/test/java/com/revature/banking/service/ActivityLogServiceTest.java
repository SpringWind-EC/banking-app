package com.revature.banking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.mongodb.client.model.Filters;
import com.revature.banking.MongoTestSupport;
import com.revature.banking.dao.mongo.MongoActivityLogDAO;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.LogSearch;

/**
 * Integration tests for ActivityLogService through the real MongoActivityLogDAO against the
 * MongoDB cluster configured through mongodb-test.properties / MONGODB_URI. Each test writes
 * logs under its own random employee ID, which MongoTestSupport removes afterwards.
 */
public class ActivityLogServiceTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    private static MongoTestSupport mongo;

    private ActivityLogService service;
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
        service = new ActivityLogService(new MongoActivityLogDAO(mongo.database()));
        employeeId = mongo.newEmployeeId();
        accountId = mongo.newAccountId();
        customerId = mongo.newAccountId();
    }

    @AfterEach
    public void tearDown() {
        mongo.cleanUp();
    }

    private String create(Action action, Instant at, String details) {
        return service.createActivityLog(new ActivityLog(employeeId, action, accountId, customerId, at, details));
    }

    private Document stored(String hexId) {
        return mongo.activityLogs().find(Filters.eq("_id", new ObjectId(hexId))).first();
    }

    private List<ActivityLog> searchMine(Action action, Instant from, Instant to) {
        return service.searchLogs(new LogSearch(employeeId, action, from, to, null, null));
    }

    @Test
    public void createPersistsLogAndReturnsItsId() {
        String id = create(Action.WIRE_TRANSFERS, NOW, "wire 250");

        assertNotNull(id);
        assertTrue(id.matches("[0-9a-f]{24}"));
        Document doc = stored(id);
        assertEquals(Long.valueOf(employeeId), doc.getLong("employeeId"));
        assertEquals("WIRE_TRANSFERS", doc.getString("actionType"));
        assertEquals(Long.valueOf(accountId), doc.getLong("accountId"));
        assertEquals(Long.valueOf(customerId), doc.getLong("customerId"));
        assertEquals(Date.from(NOW), doc.getDate("occurredAt"));
        assertEquals("wire 250", doc.getString("details"));
    }

    @Test
    public void createdLogCanBeFoundBySearch() {
        create(Action.FREEZING, NOW, "freeze account");

        List<ActivityLog> found = searchMine(null, null, null);

        assertEquals(1, found.size());
        assertEquals(Action.FREEZING, found.get(0).getActionType());
        assertEquals("freeze account", found.get(0).getDetails());
        assertEquals(NOW, found.get(0).getOccurredAt());
    }

    @Test
    public void createPropagatesValidationErrorsAndStoresNothing() {
        try {
            service.createActivityLog(new ActivityLog(employeeId, Action.FREEZING, accountId, null, NOW, " "));
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals("Activity log details are required", e.getMessage());
        }
        try {
            service.createActivityLog(null);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals("Activity log is required", e.getMessage());
        }

        assertEquals(0, mongo.countLogs(employeeId));
    }

    @Test
    public void searchFiltersByActionTypeNewestFirst() {
        create(Action.FREEZING, NOW.minusSeconds(10), "older freeze");
        create(Action.UNFREEZING, NOW.minusSeconds(5), "unfreeze");
        create(Action.FREEZING, NOW, "newer freeze");

        List<String> details = searchMine(Action.FREEZING, null, null).stream()
                .map(ActivityLog::getDetails).toList();

        assertEquals(List.of("newer freeze", "older freeze"), details);
    }

    @Test
    public void searchFiltersByTimeRange() {
        create(Action.FREEZING, NOW.minusSeconds(30), "before");
        create(Action.FREEZING, NOW.minusSeconds(10), "inside");
        create(Action.FREEZING, NOW, "at-to");

        List<String> details = searchMine(null, NOW.minusSeconds(20), NOW).stream()
                .map(ActivityLog::getDetails).toList();

        assertEquals(List.of("inside"), details);
    }

    @Test
    public void searchFiltersByAccountAndCustomer() {
        create(Action.CREATING_NOTES, NOW, "mine");
        service.createActivityLog(new ActivityLog(employeeId, Action.CREATING_NOTES, mongo.newAccountId(), null,
                NOW.minusSeconds(1), "other account"));

        List<ActivityLog> byAccount = service.searchLogs(new LogSearch(employeeId, null, null, null, accountId, null));
        List<ActivityLog> byCustomer = service.searchLogs(
                new LogSearch(employeeId, null, null, null, null, customerId));

        assertEquals(List.of("mine"), byAccount.stream().map(ActivityLog::getDetails).toList());
        assertEquals(List.of("mine"), byCustomer.stream().map(ActivityLog::getDetails).toList());
    }

    @Test
    public void searchReturnsEmptyListWhenNothingMatches() {
        create(Action.FREEZING, NOW, "freeze");

        assertTrue(searchMine(Action.WIRE_TRANSFERS, null, null).isEmpty());
    }
}
