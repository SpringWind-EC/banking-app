package com.revature.banking.dao.mongo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import com.mongodb.client.model.Filters;
import com.revature.banking.MongoTestSupport;
import com.revature.banking.model.AccountNote;

/**
 * Tests MongoAccountNoteDAO (createAccountNote and getAccountNoteById) against the real
 * MongoDB Atlas cluster configured through MONGODB_URI.
 */
public class MongoAccountNoteDAOTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    private static MongoTestSupport mongo;

    private MongoAccountNoteDAO dao;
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
        dao = new MongoAccountNoteDAO(mongo.database());
        accountId = mongo.newAccountId();
        otherAccountId = mongo.newAccountId();
    }

    @After
    public void tearDown() {
        mongo.cleanUp();
    }

    private AccountNote note(long account, String text, Instant createdAt) {
        return new AccountNote(account, 7L, "GENERAL", text, createdAt, null, Collections.emptyList(), false);
    }

    private Document stored(String hexId) {
        return mongo.accountNotes().find(Filters.eq("_id", new ObjectId(hexId))).first();
    }

    // ---- createAccountNote ----

    @Test
    public void createReturnsHexObjectIdOfStoredDocument() {
        String id = dao.createAccountNote(note(accountId, "stored", NOW));

        assertNotNull(id);
        assertTrue(id.matches("[0-9a-f]{24}"));
        assertEquals("stored", stored(id).getString("text"));
    }

    @Test
    public void createStoresAllFields() {
        String id = dao.createAccountNote(new AccountNote(accountId, 9L, "WIRE_TRANSFER", "all fields", NOW,
                321L, Arrays.asList("wire", "urgent"), true));

        Document doc = stored(id);
        assertEquals(Long.valueOf(accountId), doc.getLong("accountId"));
        assertEquals(Long.valueOf(9L), doc.getLong("employeeId"));
        assertEquals("WIRE_TRANSFER", doc.getString("category"));
        assertEquals("all fields", doc.getString("text"));
        assertEquals(Date.from(NOW), doc.getDate("createdAt"));
        assertEquals(Long.valueOf(321L), doc.getLong("relatedTransactionId"));
        assertEquals(Arrays.asList("wire", "urgent"), doc.getList("tags", String.class));
        assertEquals(Boolean.TRUE, doc.getBoolean("flag"));
    }

    @Test
    public void createOmitsRelatedTransactionIdWhenNull() {
        String id = dao.createAccountNote(note(accountId, "no transaction", NOW));

        assertFalse(stored(id).containsKey("relatedTransactionId"));
    }

    @Test
    public void createStoresEmptyTagsAsEmptyArray() {
        String id = dao.createAccountNote(note(accountId, "no tags", NOW));

        assertEquals(Collections.emptyList(), stored(id).getList("tags", String.class));
    }

    @Test
    public void createWithNullTagsViaSetterStoresEmptyArray() {
        AccountNote note = note(accountId, "null tags", NOW);
        note.setTags(null);

        String id = dao.createAccountNote(note);

        assertEquals(Collections.emptyList(), stored(id).getList("tags", String.class));
    }

    @Test
    public void createReturnsDistinctIdsForIdenticalNotes() {
        String first = dao.createAccountNote(note(accountId, "same", NOW));
        String second = dao.createAccountNote(note(accountId, "same", NOW));

        assertNotEquals(first, second);
        assertEquals(2, mongo.countNotes(accountId));
    }

    @Test
    public void createPreservesUnicodeAndSpecialCharacters() {
        String text = "  Caf\u00e9 \u2615 \"quoted\" $set {'a': 1}\nline two \uD83D\uDE00  ";

        String id = dao.createAccountNote(note(accountId, text, NOW));

        assertEquals(text, stored(id).getString("text"));
    }

    @Test
    public void createStoresVeryLongText() {
        String text = "x".repeat(200_000);

        String id = dao.createAccountNote(note(accountId, text, NOW));

        assertEquals(200_000, stored(id).getString("text").length());
    }

    @Test
    public void createTruncatesCreatedAtToMilliseconds() {
        Instant withNanos = Instant.parse("2026-11-24T19:00:00.123456789Z");

        String id = dao.createAccountNote(note(accountId, "nanos", withNanos));

        assertEquals(Date.from(Instant.parse("2026-11-24T19:00:00.123Z")), stored(id).getDate("createdAt"));
    }

    @Test(expected = NullPointerException.class)
    public void createRejectsNullNote() {
        dao.createAccountNote(null);
    }

    // ---- getAccountNoteById ----

    @Test
    public void getReturnsEmptyListWhenAccountHasNoNotes() {
        assertTrue(dao.getAccountNoteById(accountId).isEmpty());
    }

    @Test
    public void getReturnsAllFieldsOfSavedNote() {
        Instant createdAt = NOW.minusSeconds(60);
        dao.createAccountNote(new AccountNote(accountId, 7L, "WIRE_TRANSFER", "Wire follow-up", createdAt,
                555L, Arrays.asList("wire", "urgent"), true));

        List<AccountNote> notes = dao.getAccountNoteById(accountId);

        assertEquals(1, notes.size());
        AccountNote found = notes.get(0);
        assertEquals(accountId, found.getAccountId());
        assertEquals(7L, found.getEmployeeId());
        assertEquals("WIRE_TRANSFER", found.getCategory());
        assertEquals("Wire follow-up", found.getText());
        assertEquals(createdAt, found.getCreatedAt());
        assertEquals(Long.valueOf(555L), found.getRelatedTransactionId());
        assertEquals(Arrays.asList("wire", "urgent"), found.getTags());
        assertTrue(found.isFlag());
    }

    @Test
    public void getReturnsNullTransactionIdAndFalseFlagWhenNotSet() {
        dao.createAccountNote(note(accountId, "plain", NOW));

        AccountNote found = dao.getAccountNoteById(accountId).get(0);

        assertNull(found.getRelatedTransactionId());
        assertFalse(found.isFlag());
    }

    @Test
    public void getReturnsEmptyTagsWhenDocumentHasNoTagsField() {
        mongo.accountNotes().insertOne(new Document("accountId", accountId)
                .append("employeeId", 7L)
                .append("category", "GENERAL")
                .append("text", "legacy note without tags")
                .append("createdAt", Date.from(NOW)));

        List<AccountNote> notes = dao.getAccountNoteById(accountId);

        assertEquals(1, notes.size());
        assertTrue(notes.get(0).getTags().isEmpty());
        assertFalse(notes.get(0).isFlag());
    }

    @Test
    public void getTreatsMissingFlagAsFalse() {
        mongo.accountNotes().insertOne(new Document("accountId", accountId)
                .append("employeeId", 7L)
                .append("category", "SUSPICIOUS_ACTIVITY")
                .append("text", "no flag field")
                .append("createdAt", Date.from(NOW))
                .append("tags", Collections.emptyList()));

        assertFalse(dao.getAccountNoteById(accountId).get(0).isFlag());
    }

    @Test
    public void getReturnsOnlyNotesOfRequestedAccount() {
        dao.createAccountNote(note(accountId, "mine", NOW));
        dao.createAccountNote(note(otherAccountId, "someone else's", NOW));

        List<AccountNote> notes = dao.getAccountNoteById(accountId);

        assertEquals(1, notes.size());
        assertEquals("mine", notes.get(0).getText());
        assertEquals(accountId, notes.get(0).getAccountId());
    }

    @Test
    public void getReturnsEmptyListWhenOnlyOtherAccountsHaveNotes() {
        dao.createAccountNote(note(otherAccountId, "other", NOW));

        assertTrue(dao.getAccountNoteById(accountId).isEmpty());
    }

    @Test
    public void getReturnsNotesNewestFirst() {
        dao.createAccountNote(note(accountId, "middle", NOW.minusSeconds(30)));
        dao.createAccountNote(note(accountId, "oldest", NOW.minusSeconds(90)));
        dao.createAccountNote(note(accountId, "newest", NOW));

        List<AccountNote> notes = dao.getAccountNoteById(accountId);

        assertEquals(Arrays.asList("newest", "middle", "oldest"),
                Arrays.asList(notes.get(0).getText(), notes.get(1).getText(), notes.get(2).getText()));
    }

    @Test
    public void getReturnsAllNotesWhenCreatedAtTimestampsTie() {
        dao.createAccountNote(note(accountId, "tie-a", NOW));
        dao.createAccountNote(note(accountId, "tie-b", NOW));

        Set<String> texts = new HashSet<>();
        for (AccountNote n : dao.getAccountNoteById(accountId)) {
            texts.add(n.getText());
        }

        assertEquals(new HashSet<>(Arrays.asList("tie-a", "tie-b")), texts);
    }

    @Test
    public void getReturnsEveryNoteOfAnAccountWithManyNotes() {
        List<Document> documents = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            documents.add(new Document("accountId", accountId)
                    .append("employeeId", 7L)
                    .append("category", "GENERAL")
                    .append("text", "note " + i)
                    .append("createdAt", Date.from(NOW.minusSeconds(i)))
                    .append("tags", Collections.emptyList())
                    .append("flag", false));
        }
        mongo.accountNotes().insertMany(documents);

        List<AccountNote> notes = dao.getAccountNoteById(accountId);

        assertEquals(150, notes.size());
        assertEquals("note 0", notes.get(0).getText());
        assertEquals("note 149", notes.get(149).getText());
    }

    @Test
    public void getWorksForLargestPossibleAccountId() {
        long max = mongo.useAccountId(Long.MAX_VALUE);
        dao.createAccountNote(note(max, "max id", NOW));

        List<AccountNote> notes = dao.getAccountNoteById(max);

        assertEquals(1, notes.size());
        assertEquals(Long.MAX_VALUE, notes.get(0).getAccountId());
    }

    @Test
    public void getWorksForSmallestPositiveAccountId() {
        long one = mongo.useAccountId(1L);
        dao.createAccountNote(note(one, "id one", NOW));

        assertEquals(1, dao.getAccountNoteById(one).size());
    }

    @Test
    public void getReturnsEmptyListForNegativeAccountId() {
        assertTrue(dao.getAccountNoteById(-1L).isEmpty());
    }

    @Test
    public void getReturnsReadableTagsAfterRoundTrip() {
        dao.createAccountNote(new AccountNote(accountId, 7L, "GENERAL", "tags", NOW, null,
                Arrays.asList("dup", "dup", "", "UPPER"), false));

        assertEquals(Arrays.asList("dup", "dup", "", "UPPER"), dao.getAccountNoteById(accountId).get(0).getTags());
    }
}
