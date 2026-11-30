package com.revature.banking.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import com.mongodb.client.model.Filters;
import com.revature.banking.MongoTestSupport;
import com.revature.banking.dao.mongo.MongoAccountNoteDAO;
import com.revature.banking.model.AccountNote;

/**
 * Tests AccountNoteService (createAccountNote and getAccountNotesByAccountId) through the real
 * MongoAccountNoteDAO against the MongoDB Atlas cluster configured through MONGODB_URI.
 */
public class AccountNoteServiceTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    private static final long EMPLOYEE_ID = 2002L;
    private static final String TEXT = "Customer called about a pending wire.";

    private static MongoTestSupport mongo;

    private AccountNoteService service;
    private long accountId;
    private long otherAccountId;

    @BeforeClass
    public static void connect() {
        mongo = new MongoTestSupport();
    }

    @AfterClass
    public static void disconnect() {
        mongo.close();
    }

    @Before
    public void setUp() {
        service = new AccountNoteService(new MongoAccountNoteDAO(mongo.database()));
        accountId = mongo.newAccountId();
        otherAccountId = mongo.newAccountId();
    }

    @After
    public void tearDown() {
        mongo.cleanUp();
    }

    private String create(String category, Long transactionId, List<String> tags) {
        return service.createAccountNote(accountId, EMPLOYEE_ID, category, TEXT, NOW, transactionId, tags);
    }

    private Document stored(String hexId) {
        return mongo.accountNotes().find(Filters.eq("_id", new ObjectId(hexId))).first();
    }

    private void assertCreateRejected(Runnable call, String expectedMessage) {
        try {
            call.run();
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals(expectedMessage, e.getMessage());
        }
        assertEquals("Nothing may be stored for rejected input", 0, mongo.countNotes(accountId));
    }

    private void assertGetRejected(long id) {
        try {
            service.getAccountNotesByAccountId(id);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals("Invalid account ID: " + id, e.getMessage());
        }
    }

    // ---- createAccountNote: successful creation ----

    @Test
    public void createStoresNoteAndReturnsItsMongoId() {
        String id = create("WIRE_TRANSFER", 3003L, Arrays.asList("wire", "urgent"));

        assertNotNull(id);
        assertTrue(id.matches("[0-9a-f]{24}"));
        Document doc = stored(id);
        assertEquals(Long.valueOf(accountId), doc.getLong("accountId"));
        assertEquals(Long.valueOf(EMPLOYEE_ID), doc.getLong("employeeId"));
        assertEquals("WIRE_TRANSFER", doc.getString("category"));
        assertEquals(TEXT, doc.getString("text"));
        assertEquals(Date.from(NOW), doc.getDate("createdAt"));
        assertEquals(Long.valueOf(3003L), doc.getLong("relatedTransactionId"));
        assertEquals(Arrays.asList("wire", "urgent"), doc.getList("tags", String.class));
    }

    @Test
    public void createAcceptsEveryAllowedCategory() {
        for (String category : Arrays.asList("GENERAL", "CUSTOMER_CONTACT", "WIRE_TRANSFER",
                "SUSPICIOUS_ACTIVITY")) {
            create(category, 3003L, null);
        }

        assertEquals(4, mongo.countNotes(accountId));
    }

    @Test
    public void createReturnsDistinctIdsForRepeatedCalls() {
        assertNotEquals(create("GENERAL", null, null), create("GENERAL", null, null));
    }

    @Test
    public void createFlagsOnlySuspiciousActivityNotes() {
        assertEquals(Boolean.TRUE, stored(create("SUSPICIOUS_ACTIVITY", null, null)).getBoolean("flag"));
        assertEquals(Boolean.FALSE, stored(create("GENERAL", null, null)).getBoolean("flag"));
        assertEquals(Boolean.FALSE, stored(create("CUSTOMER_CONTACT", null, null)).getBoolean("flag"));
        assertEquals(Boolean.FALSE, stored(create("WIRE_TRANSFER", 1L, null)).getBoolean("flag"));
    }

    @Test
    public void createAllowsSuspiciousNoteLinkedToTransaction() {
        Document doc = stored(create("SUSPICIOUS_ACTIVITY", 3003L, null));

        assertEquals(Long.valueOf(3003L), doc.getLong("relatedTransactionId"));
        assertEquals(Boolean.TRUE, doc.getBoolean("flag"));
    }

    @Test
    public void createLeavesTransactionIdOutForNonWireNotes() {
        assertFalse(stored(create("GENERAL", null, null)).containsKey("relatedTransactionId"));
    }

    // ---- createAccountNote: ids ----

    @Test
    public void createRejectsZeroAccountId() {
        assertCreateRejected(() -> service.createAccountNote(0, EMPLOYEE_ID, "GENERAL", TEXT, NOW, null, null),
                "Invalid account ID: 0");
    }

    @Test
    public void createRejectsNegativeAccountId() {
        assertCreateRejected(() -> service.createAccountNote(-5, EMPLOYEE_ID, "GENERAL", TEXT, NOW, null, null),
                "Invalid account ID: -5");
    }

    @Test
    public void createRejectsZeroEmployeeId() {
        assertCreateRejected(() -> service.createAccountNote(accountId, 0, "GENERAL", TEXT, NOW, null, null),
                "Invalid employee ID: 0");
    }

    @Test
    public void createRejectsNegativeEmployeeId() {
        assertCreateRejected(() -> service.createAccountNote(accountId, -1, "GENERAL", TEXT, NOW, null, null),
                "Invalid employee ID: -1");
    }

    @Test
    public void createAcceptsSmallestAndLargestValidIds() {
        long one = mongo.useAccountId(1L);
        long max = mongo.useAccountId(Long.MAX_VALUE);

        service.createAccountNote(one, 1, "GENERAL", TEXT, NOW, null, null);
        service.createAccountNote(max, Long.MAX_VALUE, "GENERAL", TEXT, NOW, null, null);

        assertEquals(1, mongo.countNotes(one));
        assertEquals(1, mongo.countNotes(max));
    }

    // ---- createAccountNote: category ----

    @Test
    public void createRejectsNullCategory() {
        assertCreateRejected(() -> create(null, null, null), "Invalid category: null");
    }

    @Test
    public void createRejectsBlankCategory() {
        assertCreateRejected(() -> create("  ", null, null), "Invalid category:   ");
    }

    @Test
    public void createRejectsUnknownCategory() {
        assertCreateRejected(() -> create("FRAUD_REVIEW", null, null), "Invalid category: FRAUD_REVIEW");
    }

    @Test
    public void createRejectsLowercaseCategory() {
        assertCreateRejected(() -> create("general", null, null), "Invalid category: general");
    }

    @Test
    public void createRejectsCategoryWithSurroundingWhitespace() {
        assertCreateRejected(() -> create(" GENERAL ", null, null), "Invalid category:  GENERAL ");
    }

    // ---- createAccountNote: text ----

    @Test
    public void createRejectsNullText() {
        assertCreateRejected(
                () -> service.createAccountNote(accountId, EMPLOYEE_ID, "GENERAL", null, NOW, null, null),
                "Text cannot be null or empty");
    }

    @Test
    public void createRejectsEmptyText() {
        assertCreateRejected(
                () -> service.createAccountNote(accountId, EMPLOYEE_ID, "GENERAL", "", NOW, null, null),
                "Text cannot be null or empty");
    }

    @Test
    public void createRejectsWhitespaceOnlyText() {
        assertCreateRejected(
                () -> service.createAccountNote(accountId, EMPLOYEE_ID, "GENERAL", " \t\n ", NOW, null, null),
                "Text cannot be null or empty");
    }

    @Test
    public void createStoresTextUnchangedIncludingWhitespaceAndSpecialCharacters() {
        String text = "  Caf\u00e9 \u2615 \"quoted\" $set {'a': 1}\nline two  ";

        String id = service.createAccountNote(accountId, EMPLOYEE_ID, "GENERAL", text, NOW, null, null);

        assertEquals(text, stored(id).getString("text"));
    }

    @Test
    public void createStoresVeryLongText() {
        String text = "x".repeat(200_000);

        String id = service.createAccountNote(accountId, EMPLOYEE_ID, "GENERAL", text, NOW, null, null);

        assertEquals(200_000, stored(id).getString("text").length());
    }

    // ---- createAccountNote: createdAt, transaction id, tags ----

    @Test
    public void createRejectsNullCreatedAt() {
        assertCreateRejected(
                () -> service.createAccountNote(accountId, EMPLOYEE_ID, "GENERAL", TEXT, null, null, null),
                "CreatedAt cannot be null");
    }

    @Test
    public void createKeepsCallerSuppliedCreatedAtEvenWhenInThePast() {
        Instant past = Instant.parse("2000-01-01T00:00:00Z");

        String id = service.createAccountNote(accountId, EMPLOYEE_ID, "GENERAL", TEXT, past, null, null);

        assertEquals(Date.from(past), stored(id).getDate("createdAt"));
    }

    @Test
    public void createRejectsWireTransferWithoutTransactionId() {
        assertCreateRejected(() -> create("WIRE_TRANSFER", null, null),
                "Related transaction ID cannot be null for wire transfer notes");
    }

    @Test
    public void createTreatsNullTagsAsEmptyArray() {
        assertEquals(Collections.emptyList(), stored(create("GENERAL", null, null)).getList("tags", String.class));
    }

    @Test
    public void createStoresImmutableTagList() {
        String id = create("GENERAL", null, List.of("x", "y"));

        assertEquals(Arrays.asList("x", "y"), stored(id).getList("tags", String.class));
    }

    @Test
    public void createStoresTagsAsSnapshotOfCallerList() {
        List<String> tags = new ArrayList<>(Arrays.asList("a", "b"));

        String id = create("GENERAL", null, tags);
        tags.add("c");

        assertEquals(Arrays.asList("a", "b"), stored(id).getList("tags", String.class));
    }

    // ---- getAccountNotesByAccountId ----

    @Test
    public void getRejectsZeroAccountId() {
        assertGetRejected(0);
    }

    @Test
    public void getRejectsNegativeAccountId() {
        assertGetRejected(-5);
    }

    @Test
    public void getRejectsMinimumLongAccountId() {
        assertGetRejected(Long.MIN_VALUE);
    }

    @Test
    public void getReturnsEmptyListWhenAccountHasNoNotes() {
        assertTrue(service.getAccountNotesByAccountId(accountId).isEmpty());
    }

    @Test
    public void getReturnsNoteCreatedThroughService() {
        Instant createdAt = NOW.minusSeconds(10);
        service.createAccountNote(accountId, 7L, "WIRE_TRANSFER", "Wire follow-up", createdAt, 555L,
                List.of("wire"));

        List<AccountNote> notes = service.getAccountNotesByAccountId(accountId);

        assertEquals(1, notes.size());
        AccountNote found = notes.get(0);
        assertEquals(accountId, found.getAccountId());
        assertEquals(7L, found.getEmployeeId());
        assertEquals("WIRE_TRANSFER", found.getCategory());
        assertEquals("Wire follow-up", found.getText());
        assertEquals(createdAt, found.getCreatedAt());
        assertEquals(Long.valueOf(555L), found.getRelatedTransactionId());
        assertEquals(List.of("wire"), found.getTags());
        assertFalse(found.isFlag());
    }

    @Test
    public void getReturnsSuspiciousActivityNoteFlagged() {
        service.createAccountNote(accountId, 7L, "SUSPICIOUS_ACTIVITY", "Odd pattern", NOW, null, null);

        AccountNote found = service.getAccountNotesByAccountId(accountId).get(0);

        assertTrue(found.isFlag());
        assertNull(found.getRelatedTransactionId());
        assertTrue(found.getTags().isEmpty());
    }

    @Test
    public void getReturnsOnlyNotesOfRequestedAccountNewestFirst() {
        service.createAccountNote(accountId, 7L, "GENERAL", "oldest", NOW.minusSeconds(60), null, null);
        service.createAccountNote(accountId, 7L, "CUSTOMER_CONTACT", "newest", NOW, null, null);
        service.createAccountNote(otherAccountId, 7L, "GENERAL", "other account", NOW, null, null);

        List<AccountNote> notes = service.getAccountNotesByAccountId(accountId);

        assertEquals(2, notes.size());
        assertEquals("newest", notes.get(0).getText());
        assertEquals("oldest", notes.get(1).getText());
        assertEquals(1, service.getAccountNotesByAccountId(otherAccountId).size());
    }

    @Test
    public void getReturnsNotesCreatedForBoundaryAccountIds() {
        long one = mongo.useAccountId(1L);
        long max = mongo.useAccountId(Long.MAX_VALUE);
        service.createAccountNote(one, 1, "GENERAL", "id one", NOW, null, null);
        service.createAccountNote(max, 1, "GENERAL", "id max", NOW, null, null);

        assertEquals("id one", service.getAccountNotesByAccountId(one).get(0).getText());
        assertEquals("id max", service.getAccountNotesByAccountId(max).get(0).getText());
    }

    @Test
    public void getReturnsUnicodeTextUnchanged() {
        String text = "  Caf\u00e9 \u2615 \"quoted\" $set {'a': 1}\nline two  ";
        service.createAccountNote(accountId, 7L, "GENERAL", text, NOW, null, null);

        assertEquals(text, service.getAccountNotesByAccountId(accountId).get(0).getText());
    }

    @Test
    public void getReturnsNewNoteOnSecondCallAfterAnotherIsAdded() {
        service.createAccountNote(accountId, 7L, "GENERAL", "first", NOW.minusSeconds(5), null, null);
        assertEquals(1, service.getAccountNotesByAccountId(accountId).size());

        service.createAccountNote(accountId, 7L, "GENERAL", "second", NOW, null, null);

        List<AccountNote> notes = service.getAccountNotesByAccountId(accountId);
        assertEquals(2, notes.size());
        assertEquals("second", notes.get(0).getText());
    }
}
