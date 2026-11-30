package com.revature.banking.dao.mongo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.mongodb.client.model.Filters;
import com.revature.banking.MongoTestSupport;
import com.revature.banking.dao.ActivityLogDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.exception.NoteAuditException;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.LogSearch;

/**
 * Verifies that MongoAccountNoteDAO.createAccountNote automatically writes a CREATING_NOTES
 * activity log, against the real MongoDB cluster configured through mongodb-test.properties /
 * MONGODB_URI. Logs are read back through MongoActivityLogDAO and removed by MongoTestSupport.
 */
public class MongoAccountNoteDAOActivityLogTest {

    private static MongoTestSupport mongo;

    private MongoAccountNoteDAO noteDao;
    private MongoActivityLogDAO logDao;
    private long employeeId;
    private long accountId;
    private long otherAccountId;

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
        noteDao = new MongoAccountNoteDAO(mongo.database());
        logDao = new MongoActivityLogDAO(mongo.database());
        employeeId = mongo.newEmployeeId();
        accountId = mongo.newAccountId();
        otherAccountId = mongo.newAccountId();
    }

    @AfterEach
    public void tearDown() {
        mongo.cleanUp();
    }

    private AccountNote note(long account, Instant createdAt) {
        return new AccountNote(account, employeeId, "note text", createdAt, null, List.of("general"));
    }

    private List<ActivityLog> logsOf(long account) {
        return logDao.searchLogs(new LogSearch(employeeId, null, null, null, account, null));
    }

    @Test
    public void preservesTheSavedNoteIdWhenItsAuditFails() {
        DataAccessException failure = new DataAccessException("Audit unavailable", null);
        var dao = new MongoAccountNoteDAO(mongo.database(), new ActivityLogDAO() {
            @Override
            public String createAcctivityLog(ActivityLog log) {
                throw failure;
            }

            @Override
            public List<ActivityLog> searchLogs(LogSearch search) {
                throw new AssertionError("The note write must not search logs.");
            }
        });

        NoteAuditException result = assertThrows(NoteAuditException.class,
                () -> dao.createAccountNote(note(accountId, Instant.now())));

        List<Document> stored = mongo.accountNotes().find(Filters.eq("accountId", accountId)).into(new ArrayList<>());
        assertEquals(1, stored.size());
        assertEquals(stored.getFirst().getObjectId("_id").toHexString(), result.getNoteId());
        assertSame(failure, result.getCause());
        assertTrue(logsOf(accountId).isEmpty());
    }

    @Test
    public void creatingNoteWritesOneCreatingNotesLog() {
        String noteId = noteDao.createAccountNote(note(accountId, Instant.now()));

        List<ActivityLog> logs = logsOf(accountId);

        assertEquals(1, logs.size());
        ActivityLog log = logs.get(0);
        assertEquals(Long.valueOf(employeeId), log.getEmployeeId());
        assertEquals(Action.CREATING_NOTES, log.getActionType());
        assertEquals(Long.valueOf(accountId), log.getAccountId());
        assertNull(log.getCustomerId());
        assertEquals("Created account note " + noteId, log.getDetails());
    }

    @Test
    public void logDetailsReferenceTheReturnedNoteId() {
        String noteId = noteDao.createAccountNote(note(accountId, Instant.now()));

        assertTrue(noteId.matches("[0-9a-f]{24}"));
        assertEquals("Created account note " + noteId, logsOf(accountId).get(0).getDetails());
    }

    @Test
    public void logTimestampIsWhenNoteWasCreatedNotTheNotesCreatedAt() {
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        noteDao.createAccountNote(note(accountId, Instant.parse("2020-01-01T00:00:00Z")));
        Instant after = Instant.now();

        Instant occurredAt = logsOf(accountId).get(0).getOccurredAt();

        assertTrue(!occurredAt.isBefore(before) && !occurredAt.isAfter(after),
                "log timestamp " + occurredAt + " should be within [" + before + ", " + after + "]");
    }

    @Test
    public void eachNoteGetsItsOwnLog() {
        String first = noteDao.createAccountNote(note(accountId, Instant.now()));
        String second = noteDao.createAccountNote(note(accountId, Instant.now()));

        List<String> details = logsOf(accountId).stream().map(ActivityLog::getDetails).toList();

        assertEquals(2, details.size());
        assertTrue(details.contains("Created account note " + first));
        assertTrue(details.contains("Created account note " + second));
    }

    @Test
    public void logIsRecordedAgainstTheNotesAccountOnly() {
        noteDao.createAccountNote(note(accountId, Instant.now()));

        assertEquals(1, logsOf(accountId).size());
        assertTrue(logsOf(otherAccountId).isEmpty());
    }

    @Test
    public void logIsFoundBySearchingForCreatingNotesActionOfTheEmployee() {
        noteDao.createAccountNote(note(accountId, Instant.now()));
        noteDao.createAccountNote(note(otherAccountId, Instant.now()));

        List<ActivityLog> logs = logDao.searchLogs(
                new LogSearch(employeeId, Action.CREATING_NOTES, null, null, null, null));
        List<ActivityLog> otherActions = logDao.searchLogs(
                new LogSearch(employeeId, Action.FREEZING, null, null, null, null));

        assertEquals(Set.of(accountId, otherAccountId),
                Set.copyOf(logs.stream().map(ActivityLog::getAccountId).toList()));
        assertTrue(otherActions.isEmpty());
    }

    @Test
    public void logStoresOnlyTheExpectedFields() {
        noteDao.createAccountNote(note(accountId, Instant.now()));

        Document doc = mongo.activityLogs().find(Filters.eq("employeeId", employeeId)).first();

        assertEquals(Set.of("_id", "employeeId", "actionType", "accountId", "occurredAt", "details"), doc.keySet());
    }

    @Test
    public void noteWithRelatedTransactionStillGetsALog() {
        noteDao.createAccountNote(new AccountNote(accountId, employeeId, "with transaction", Instant.now(),
                987L, List.of("wire-transfer")));

        assertEquals(1, logsOf(accountId).size());
        assertEquals(1, mongo.countNotes(accountId));
    }

    @Test
    public void creatingNoteDoesNotChangeStoredNoteCount() {
        noteDao.createAccountNote(note(accountId, Instant.now()));
        noteDao.createAccountNote(note(accountId, Instant.now()));

        assertEquals(2, mongo.countNotes(accountId));
        assertEquals(2, mongo.countLogs(employeeId));
    }

    @Test
    public void rejectedNoteWritesNoLog() {
        try {
            noteDao.createAccountNote(new AccountNote(accountId, employeeId, "no tags", Instant.now(), null,
                    List.of()));
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertEquals("At least one tag is required", expected.getMessage());
        }

        assertEquals(0, mongo.countNotes(accountId));
        assertEquals(0, mongo.countLogs(employeeId));
    }
}
