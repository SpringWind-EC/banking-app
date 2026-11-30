package com.revature.banking.dao.mongo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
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
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.NoteSearch.TagMatch;

/**
 * Tests MongoAccountNoteDAO create and get-by-account-id behavior, plus per-tag, search,
 * distinct-tag and open-flag basics, against the real MongoDB Atlas cluster configured through
 * MONGODB_URI. Detailed query behavior is in MongoAccountNoteDAOQueryTest.
 */
public class MongoAccountNoteDAOTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    private static MongoTestSupport mongo;

    private MongoAccountNoteDAO dao;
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
        dao = new MongoAccountNoteDAO(mongo.database());
        accountId = mongo.newAccountId();
        otherAccountId = mongo.newAccountId();
    }

    @AfterEach
    public void tearDown() {
        mongo.cleanUp();
    }

    private AccountNote note(long account, String text, Instant createdAt) {
        return new AccountNote(account, 7L, text, createdAt, null, List.of("general"));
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
        String id = dao.createAccountNote(new AccountNote(accountId, 9L, "all fields", NOW,
                321L, List.of("wire-transfer", "suspicious-activity")));

        Document doc = stored(id);
        assertEquals(Long.valueOf(accountId), doc.getLong("accountId"));
        assertEquals(Long.valueOf(9L), doc.getLong("employeeId"));
        assertFalse(doc.containsKey("category"));
        assertEquals("all fields", doc.getString("text"));
        assertEquals(Date.from(NOW), doc.getDate("createdAt"));
        assertEquals(Long.valueOf(321L), doc.getLong("relatedTransactionId"));
        assertEquals(List.of("wire-transfer", "suspicious-activity"), doc.getList("tags", String.class));
        assertFalse(doc.containsKey("flag"));
    }

    @Test
    public void createOmitsRelatedTransactionIdWhenNull() {
        String id = dao.createAccountNote(note(accountId, "no transaction", NOW));

        assertFalse(stored(id).containsKey("relatedTransactionId"));
    }

    @Test
    public void createRejectsMissingTags() {
        assertThrows(IllegalArgumentException.class,
                () -> dao.createAccountNote(new AccountNote(accountId, 7L, "no tags", NOW, null, List.of())));
    }

    @Test
    public void createRejectsTagsClearedViaSetter() {
        AccountNote note = note(accountId, "null tags", NOW);
        note.setTags(null);

        assertThrows(IllegalArgumentException.class, () -> dao.createAccountNote(note));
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

    @Test
    public void createStoresOnlyTheExpectedFields() {
        Document withTransaction = stored(dao.createAccountNote(new AccountNote(accountId, 9L, "t", NOW,
                321L, List.of("general"))));
        Document without = stored(dao.createAccountNote(note(accountId, "t", NOW)));

        assertEquals(Set.of("_id", "accountId", "employeeId", "text", "createdAt", "tags", "relatedTransactionId"),
                withTransaction.keySet());
        assertEquals(Set.of("_id", "accountId", "employeeId", "text", "createdAt", "tags"), without.keySet());
    }

    @Test
    public void createStoresTagsExactlyAsGivenWithoutNormalizing() {
        String id = dao.createAccountNote(new AccountNote(accountId, 7L, "raw", NOW, null,
                List.of("Mixed Case", "dup", "dup")));

        assertEquals(List.of("Mixed Case", "dup", "dup"), stored(id).getList("tags", String.class));
    }

    @Test
    public void createStoresSnapshotOfNoteTagsTakenAtConstruction() {
        List<String> tags = new ArrayList<>(List.of("a"));
        AccountNote note = new AccountNote(accountId, 7L, "snapshot", NOW, null, tags);
        tags.add("b");

        assertEquals(List.of("a"), stored(dao.createAccountNote(note)).getList("tags", String.class));
    }

    @Test
    public void createRejectedNoteIsNotStored() {
        try {
            dao.createAccountNote(new AccountNote(accountId, 7L, "no tags", NOW, null, List.of()));
        } catch (IllegalArgumentException expected) {
            assertEquals("At least one tag is required", expected.getMessage());
        }

        assertEquals(0, mongo.countNotes(accountId));
    }

    @Test
    public void createRejectsNullNote() {
        assertThrows(NullPointerException.class, () -> dao.createAccountNote(null));
    }

    // ---- getAccountNoteById ----

    @Test
    public void getReturnsEmptyListWhenAccountHasNoNotes() {
        assertTrue(dao.getAccountNoteById(accountId).isEmpty());
    }

    @Test
    public void getReturnsAllFieldsOfSavedNote() {
        Instant createdAt = NOW.minusSeconds(60);
        dao.createAccountNote(new AccountNote(accountId, 7L, "Wire follow-up", createdAt,
                555L, List.of("wire-transfer", "suspicious-activity")));

        List<AccountNote> notes = dao.getAccountNoteById(accountId);

        assertEquals(1, notes.size());
        AccountNote found = notes.get(0);
        assertEquals(accountId, found.getAccountId());
        assertEquals(7L, found.getEmployeeId());
        assertEquals("Wire follow-up", found.getText());
        assertEquals(createdAt, found.getCreatedAt());
        assertEquals(Long.valueOf(555L), found.getRelatedTransactionId());
        assertEquals(List.of("wire-transfer", "suspicious-activity"), found.getTags());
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
    public void getByTagMatchesNotesWithAnyRequestedTagNewestFirst() {
        String reviewTag = "review-" + accountId;
        String followUpTag = "follow-up-" + accountId;
        dao.createAccountNote(new AccountNote(accountId, 7L, "review and follow-up", NOW, null,
                List.of(reviewTag, followUpTag)));
        dao.createAccountNote(new AccountNote(otherAccountId, 7L, "review only", NOW.minusSeconds(1), null,
                List.of(reviewTag)));

        assertEquals(List.of(accountId, otherAccountId), dao.getAccountNoteByTag(reviewTag, followUpTag)
                .stream().map(AccountNote::getAccountId).toList());
        assertEquals(List.of(accountId), dao.getAccountNoteByTag(followUpTag)
                .stream().map(AccountNote::getAccountId).toList());
    }

    @Test
    public void searchAllRequiresEveryTagAndKeepsStoredTags() {
        String reviewTag = "review-" + accountId;
        String followUpTag = "follow-up-" + accountId;
        List<String> tags = List.of(reviewTag, followUpTag);
        dao.createAccountNote(new AccountNote(accountId, 7L, "review and follow-up", NOW, null, tags));
        dao.createAccountNote(new AccountNote(otherAccountId, 7L, "review only", NOW.minusSeconds(1), null,
                List.of(reviewTag)));

        List<AccountNote> notes = dao.searchNotes(new NoteSearch(null, null, null, null, tags, TagMatch.ALL));

        assertEquals(1, notes.size());
        assertEquals(accountId, notes.get(0).getAccountId());
        assertEquals(tags, notes.get(0).getTags());
    }

    @Test
    public void distinctTagsListEachTagOnce() {
        String reviewTag = "review-" + accountId;
        String followUpTag = "follow-up-" + accountId;
        dao.createAccountNote(new AccountNote(accountId, 7L, "one", NOW, null, List.of(reviewTag, followUpTag)));
        dao.createAccountNote(new AccountNote(otherAccountId, 7L, "two", NOW, null, List.of(reviewTag)));

        List<String> distinctTags = dao.findDistinctTags();

        assertTrue(distinctTags.containsAll(List.of(reviewTag, followUpTag)));
        assertEquals(1L, distinctTags.stream().filter(reviewTag::equals).count());
    }

    @Test
    public void openFlagListsAnAccountOnceEvenWithRepeatedFlags() {
        List<String> suspiciousTags = List.of("suspicious-activity");
        dao.createAccountNote(new AccountNote(accountId, 7L, "first flag", NOW.minusSeconds(3), null,
                suspiciousTags));
        dao.createAccountNote(new AccountNote(accountId, 7L, "second flag", NOW.minusSeconds(2), null,
                suspiciousTags));

        assertEquals(1L, dao.findOpenFlag().stream().filter(id -> id == accountId).count());
    }

    @Test
    public void openFlagClosesOnResolutionAndReopensOnNewerFlag() {
        List<String> suspiciousTags = List.of("suspicious-activity");
        dao.createAccountNote(new AccountNote(accountId, 7L, "flag", NOW.minusSeconds(3), null, suspiciousTags));
        dao.createAccountNote(new AccountNote(accountId, 7L, "resolved", NOW.minusSeconds(1), null,
                List.of("resolved")));
        dao.createAccountNote(new AccountNote(otherAccountId, 7L, "other account flag", NOW, null, suspiciousTags));
        List<Long> afterResolution = dao.findOpenFlag();
        assertFalse(afterResolution.contains(accountId));
        assertTrue(afterResolution.contains(otherAccountId));

        dao.createAccountNote(new AccountNote(accountId, 7L, "reopened", NOW, null, suspiciousTags));
        assertTrue(dao.findOpenFlag().contains(accountId));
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
                    .append("text", "note " + i)
                    .append("createdAt", Date.from(NOW.minusSeconds(i)))
                    .append("tags", List.of("general")));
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
    public void getReadsNoteWithoutTagsFieldAsEmptyTagList() {
        mongo.accountNotes().insertOne(new Document("accountId", accountId)
                .append("employeeId", 7L)
                .append("text", "legacy")
                .append("createdAt", Date.from(NOW)));

        AccountNote found = dao.getAccountNoteById(accountId).get(0);

        assertTrue(found.getTags().isEmpty());
        assertFalse(found.isFlag());
        assertNull(found.getRelatedTransactionId());
    }

    @Test
    public void getReturnsReadableTagsAfterRoundTrip() {
        dao.createAccountNote(new AccountNote(accountId, 7L, "tags", NOW, null,
                List.of("customer-request", "fraud-review")));

        assertEquals(List.of("customer-request", "fraud-review"), dao.getAccountNoteById(accountId).get(0).getTags());
    }
}
