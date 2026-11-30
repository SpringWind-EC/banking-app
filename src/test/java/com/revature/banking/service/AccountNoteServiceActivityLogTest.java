package com.revature.banking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.revature.banking.MongoTestSupport;
import com.revature.banking.dao.mongo.MongoAccountNoteDAO;
import com.revature.banking.dao.mongo.MongoActivityLogDAO;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.LogSearch;

/**
 * Verifies the end-to-end flow AccountNoteService.createAccountNote -> automatic CREATING_NOTES
 * activity log -> ActivityLogService.searchLogs, against the real MongoDB cluster configured
 * through mongodb-test.properties / MONGODB_URI.
 */
public class AccountNoteServiceActivityLogTest {

    private static final String TEXT = "Customer called about a pending wire.";

    private static MongoTestSupport mongo;

    private AccountNoteService noteService;
    private ActivityLogService logService;
    private long employeeId;
    private long accountId;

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
        noteService = new AccountNoteService(new MongoAccountNoteDAO(mongo.database()));
        logService = new ActivityLogService(new MongoActivityLogDAO(mongo.database()));
        employeeId = mongo.newEmployeeId();
        accountId = mongo.newAccountId();
    }

    @AfterEach
    public void tearDown() {
        mongo.cleanUp();
    }

    private List<ActivityLog> myLogs() {
        return logService.searchLogs(new LogSearch(employeeId, Action.CREATING_NOTES, null, null, accountId, null));
    }

    private void assertRejected(Runnable call) {
        try {
            call.run();
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void creatingNoteThroughServiceLogsItForTheEmployeeAndAccount() {
        Instant before = Instant.now().minusMillis(1);
        String noteId = noteService.createAccountNote(accountId, employeeId, TEXT, Instant.now(), null,
                List.of("Wire Transfer"));

        List<ActivityLog> logs = myLogs();

        assertEquals(1, logs.size());
        assertEquals("Created account note " + noteId, logs.get(0).getDetails());
        assertEquals(Long.valueOf(employeeId), logs.get(0).getEmployeeId());
        assertEquals(Long.valueOf(accountId), logs.get(0).getAccountId());
        assertTrue(!logs.get(0).getOccurredAt().isBefore(before));
    }

    @Test
    public void everyCreatedNoteAddsOneMoreLogNewestFirst() throws InterruptedException {
        String first = noteService.createAccountNote(accountId, employeeId, TEXT, Instant.now(), null,
                List.of("general"));
        Thread.sleep(5);
        String second = noteService.createAccountNote(accountId, employeeId, TEXT, Instant.now(), 42L,
                List.of("general"));

        List<String> details = myLogs().stream().map(ActivityLog::getDetails).toList();

        assertEquals(List.of("Created account note " + second, "Created account note " + first), details);
    }

    @Test
    public void notesWithoutAccountOrEmployeeDoNotLeaveLogs() {
        assertRejected(() -> noteService.createAccountNote(0, employeeId, TEXT, Instant.now(), null,
                List.of("general")));
        assertRejected(() -> noteService.createAccountNote(accountId, 0, TEXT, Instant.now(), null,
                List.of("general")));

        assertEquals(0, mongo.countLogs(employeeId));
    }

    @Test
    public void notesRejectedByServiceValidationDoNotLeaveLogs() {
        assertRejected(() -> noteService.createAccountNote(accountId, employeeId, " ", Instant.now(), null,
                List.of("general")));
        assertRejected(() -> noteService.createAccountNote(accountId, employeeId, TEXT, null, null,
                List.of("general")));
        assertRejected(() -> noteService.createAccountNote(accountId, employeeId, TEXT, Instant.now(), null,
                List.of()));
        assertRejected(() -> noteService.createAccountNote(accountId, employeeId, TEXT, Instant.now(), null,
                List.of("!!!")));

        assertEquals(0, mongo.countLogs(employeeId));
        assertEquals(0, mongo.countNotes(accountId));
    }

    @Test
    public void readingNotesDoesNotAddLogs() {
        noteService.createAccountNote(accountId, employeeId, TEXT, Instant.now(), null, List.of("general"));

        noteService.getAccountNotesByAccountId(accountId);
        noteService.getAccountNotesByTag("general");
        noteService.findDistinctTags();

        assertEquals(1, mongo.countLogs(employeeId));
    }
}
