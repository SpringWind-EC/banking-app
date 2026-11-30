package com.revature.banking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.mongodb.client.model.Filters;
import com.revature.banking.MongoTestSupport;
import com.revature.banking.dao.mongo.MongoAccountNoteDAO;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.NoteSearch.TagMatch;

/**
 * Integration tests for AccountNoteService through the real MongoAccountNoteDAO against the
 * MongoDB Atlas cluster configured through MONGODB_URI. Covers createAccountNote,
 * getAccountNotes, getAccountNotesByAccountId, getAccountNotesByTag, searchAccountNotes,
 * findDistinctTags and findOpenFlag. The collection is shared, so queries that span accounts
 * only assert on the notes created by the running test (see {@link #mine}).
 * Argument handling that needs no database is covered by AccountNoteServiceUnitTest.
 */
public class AccountNoteServiceTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    private static final long EMPLOYEE_ID = 2002L;
    private static final String TEXT = "Customer called about a pending wire.";

    private static MongoTestSupport mongo;

    private AccountNoteService service;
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
        service = new AccountNoteService(new MongoAccountNoteDAO(mongo.database()));
        accountId = mongo.newAccountId();
        otherAccountId = mongo.newAccountId();
    }

    @AfterEach
    public void tearDown() {
        mongo.cleanUp();
    }

    private String create(Long transactionId, List<String> tags) {
        return service.createAccountNote(accountId, EMPLOYEE_ID, TEXT, NOW, transactionId, tags);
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
        assertEquals(0, mongo.countNotes(accountId), "Nothing may be stored for rejected input");
    }

    /** Keeps only notes belonging to this test's accounts, in the order returned. */
    private List<AccountNote> mine(List<AccountNote> notes) {
        return notes.stream()
                .filter(n -> n.getAccountId() == accountId || n.getAccountId() == otherAccountId)
                .collect(Collectors.toList());
    }

    private static List<String> texts(List<AccountNote> notes) {
        return notes.stream().map(AccountNote::getText).collect(Collectors.toList());
    }

    /** A tag no other test or leftover data uses, so cross-account queries stay deterministic. */
    private String uniqueTag(String label) {
        return label + "-" + accountId;
    }

    private void note(long account, long employee, String text, Instant createdAt, String... tags) {
        service.createAccountNote(account, employee, text, createdAt, null, Arrays.asList(tags));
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
        String id = create(3003L, List.of("wire-transfer", "urgent"));

        assertNotNull(id);
        assertTrue(id.matches("[0-9a-f]{24}"));
        Document doc = stored(id);
        assertEquals(Long.valueOf(accountId), doc.getLong("accountId"));
        assertEquals(Long.valueOf(EMPLOYEE_ID), doc.getLong("employeeId"));
        assertFalse(doc.containsKey("category"));
        assertEquals(TEXT, doc.getString("text"));
        assertEquals(Date.from(NOW), doc.getDate("createdAt"));
        assertEquals(Long.valueOf(3003L), doc.getLong("relatedTransactionId"));
        assertEquals(List.of("wire-transfer", "urgent"), doc.getList("tags", String.class));
    }

    @Test
    public void createAcceptsCustomTags() {
        String id = create(null, List.of("fraud-review", "identity-verified"));
        assertEquals(List.of("fraud-review", "identity-verified"), stored(id).getList("tags", String.class));
    }

    @Test
    public void createReturnsDistinctIdsForRepeatedCalls() {
        assertNotEquals(create(null, List.of("general")), create(null, List.of("general")));
    }

    @Test
    public void createFlagsOnlySuspiciousActivityNotes() {
        create(null, List.of("Customer Request", " Suspicious Activity "));
        create(null, List.of("general"));

        List<AccountNote> notes = service.getAccountNotesByAccountId(accountId);
        assertEquals(1L, notes.stream().filter(AccountNote::isFlag).count());
        assertTrue(notes.stream().anyMatch(note -> note.isFlag() && note.getTags().contains("customer-request")));
    }

    @Test
    public void createAllowsSuspiciousNoteLinkedToTransaction() {
        Document doc = stored(create(3003L, List.of("suspicious-activity")));

        assertEquals(Long.valueOf(3003L), doc.getLong("relatedTransactionId"));
        assertEquals(List.of("suspicious-activity"), doc.getList("tags", String.class));
    }

    @Test
    public void createOmitsTransactionIdFieldWhenNull() {
        assertFalse(stored(create(null, List.of("general"))).containsKey("relatedTransactionId"));
    }

    // ---- createAccountNote: ids ----

    @Test
    public void createRejectsZeroAccountId() {
        assertCreateRejected(() -> service.createAccountNote(0, EMPLOYEE_ID, TEXT, NOW, null, List.of("general")),
                "Invalid account ID: 0");
    }

    @Test
    public void createRejectsNegativeAccountId() {
        assertCreateRejected(() -> service.createAccountNote(-5, EMPLOYEE_ID, TEXT, NOW, null, List.of("general")),
                "Invalid account ID: -5");
    }

    @Test
    public void createRejectsZeroEmployeeId() {
        assertCreateRejected(() -> service.createAccountNote(accountId, 0, TEXT, NOW, null, List.of("general")),
                "Invalid employee ID: 0");
    }

    @Test
    public void createRejectsNegativeEmployeeId() {
        assertCreateRejected(() -> service.createAccountNote(accountId, -1, TEXT, NOW, null, List.of("general")),
                "Invalid employee ID: -1");
    }

    @Test
    public void createAcceptsSmallestAndLargestValidIds() {
        long one = mongo.useAccountId(1L);
        long max = mongo.useAccountId(Long.MAX_VALUE);

        service.createAccountNote(one, 1, TEXT, NOW, null, List.of("general"));
        service.createAccountNote(max, Long.MAX_VALUE, TEXT, NOW, null, List.of("general"));

        assertEquals(1, mongo.countNotes(one));
        assertEquals(1, mongo.countNotes(max));
    }

    // ---- createAccountNote: tag validation ----

    @Test
    public void createRejectsNullTagList() {
        assertCreateRejected(() -> create(null, null), "At least one tag is required");
    }

    @Test
    public void createRejectsEmptyTagList() {
        assertCreateRejected(() -> create(null, List.of()), "At least one tag is required");
    }

    @Test
    public void createRejectsBlankTag() {
        assertCreateRejected(() -> create(null, List.of("general", "  ")), "Tag must contain a letter or number");
    }

    @Test
    public void createRejectsTagWithoutLettersOrNumbers() {
        assertCreateRejected(() -> create(null, List.of("---")), "Tag must contain a letter or number");
    }

    @Test
    public void createRejectsNullTag() {
        assertCreateRejected(() -> create(null, Collections.singletonList(null)),
                "Tag must contain a letter or number");
    }

    // ---- createAccountNote: text ----

    @Test
    public void createRejectsNullText() {
        assertCreateRejected(
                () -> service.createAccountNote(accountId, EMPLOYEE_ID, null, NOW, null, List.of("general")),
                "Text cannot be null or empty");
    }

    @Test
    public void createRejectsEmptyText() {
        assertCreateRejected(
                () -> service.createAccountNote(accountId, EMPLOYEE_ID, "", NOW, null, List.of("general")),
                "Text cannot be null or empty");
    }

    @Test
    public void createRejectsWhitespaceOnlyText() {
        assertCreateRejected(
                () -> service.createAccountNote(accountId, EMPLOYEE_ID, " \t\n ", NOW, null, List.of("general")),
                "Text cannot be null or empty");
    }

    @Test
    public void createStoresTextUnchangedIncludingWhitespaceAndSpecialCharacters() {
        String text = "  Caf\u00e9 \u2615 \"quoted\" $set {'a': 1}\nline two  ";

        String id = service.createAccountNote(accountId, EMPLOYEE_ID, text, NOW, null, List.of("general"));

        assertEquals(text, stored(id).getString("text"));
    }

    @Test
    public void createStoresVeryLongText() {
        String text = "x".repeat(200_000);

        String id = service.createAccountNote(accountId, EMPLOYEE_ID, text, NOW, null, List.of("general"));

        assertEquals(200_000, stored(id).getString("text").length());
    }

    // ---- createAccountNote: createdAt, transaction id, tags ----

    @Test
    public void createRejectsNullCreatedAt() {
        assertCreateRejected(
                () -> service.createAccountNote(accountId, EMPLOYEE_ID, TEXT, null, null, List.of("general")),
                "CreatedAt cannot be null");
    }

    @Test
    public void createKeepsCallerSuppliedCreatedAtEvenWhenInThePast() {
        Instant past = Instant.parse("2000-01-01T00:00:00Z");

        String id = service.createAccountNote(accountId, EMPLOYEE_ID, TEXT, past, null, List.of("general"));

        assertEquals(Date.from(past), stored(id).getDate("createdAt"));
    }

    @Test
    public void createAllowsWireTransferTagWithoutTransactionId() {
        Document doc = stored(create(null, List.of("wire-transfer")));
        assertFalse(doc.containsKey("relatedTransactionId"));
        assertEquals(List.of("wire-transfer"), doc.getList("tags", String.class));
    }

    @Test
    public void createNormalizesAndDeduplicatesTags() {
        Document doc = stored(create(null, List.of(" Customer Request ", "customer-request", "FRAUD_REVIEW")));
        assertEquals(List.of("customer-request", "fraud-review"), doc.getList("tags", String.class));
    }

    @Test
    public void createStoresTagsInTheOrderGiven() {
        String id = create(null, List.of("y", "x"));

        assertEquals(Arrays.asList("y", "x"), stored(id).getList("tags", String.class));
    }

    @Test
    public void createStoresUnicodeTagsLowercasedWithoutStrippingLetters() {
        String id = create(null, List.of("  \u00c9T\u00c9 Caf\u00e9  "));

        assertEquals(List.of("\u00e9t\u00e9-caf\u00e9"), stored(id).getList("tags", String.class));
    }

    @Test
    public void createRejectsWhenAnyTagIsInvalidEvenIfOthersAreValid() {
        assertCreateRejected(() -> create(null, List.of("general", "urgent", "***")),
                "Tag must contain a letter or number");
    }

    @Test
    public void createStoresTagsAsSnapshotOfCallerList() {
        List<String> tags = new ArrayList<>(Arrays.asList("a", "b"));

        String id = create(null, tags);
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
        service.createAccountNote(accountId, 7L, "Wire follow-up", createdAt, 555L,
                List.of("wire-transfer"));

        List<AccountNote> notes = service.getAccountNotesByAccountId(accountId);

        assertEquals(1, notes.size());
        AccountNote found = notes.get(0);
        assertEquals(accountId, found.getAccountId());
        assertEquals(7L, found.getEmployeeId());
        assertEquals("Wire follow-up", found.getText());
        assertEquals(createdAt, found.getCreatedAt());
        assertEquals(Long.valueOf(555L), found.getRelatedTransactionId());
        assertEquals(List.of("wire-transfer"), found.getTags());
        assertFalse(found.isFlag());
    }

    @Test
    public void getReturnsSuspiciousActivityNoteFlagged() {
        service.createAccountNote(accountId, 7L, "Odd pattern", NOW, null, List.of("suspicious-activity"));

        AccountNote found = service.getAccountNotesByAccountId(accountId).get(0);

        assertTrue(found.isFlag());
        assertNull(found.getRelatedTransactionId());
        assertEquals(List.of("suspicious-activity"), found.getTags());
    }

    @Test
    public void getReturnsOnlyNotesOfRequestedAccountNewestFirst() {
        service.createAccountNote(accountId, 7L, "oldest", NOW.minusSeconds(60), null, List.of("general"));
        service.createAccountNote(accountId, 7L, "newest", NOW, null, List.of("customer-contact"));
        service.createAccountNote(otherAccountId, 7L, "other account", NOW, null, List.of("general"));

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
        service.createAccountNote(one, 1, "id one", NOW, null, List.of("general"));
        service.createAccountNote(max, 1, "id max", NOW, null, List.of("general"));

        assertEquals("id one", service.getAccountNotesByAccountId(one).get(0).getText());
        assertEquals("id max", service.getAccountNotesByAccountId(max).get(0).getText());
    }

    @Test
    public void getReturnsUnicodeTextUnchanged() {
        String text = "  Caf\u00e9 \u2615 \"quoted\" $set {'a': 1}\nline two  ";
        service.createAccountNote(accountId, 7L, text, NOW, null, List.of("general"));

        assertEquals(text, service.getAccountNotesByAccountId(accountId).get(0).getText());
    }

    @Test
    public void getReturnsNewNoteOnSecondCallAfterAnotherIsAdded() {
        service.createAccountNote(accountId, 7L, "first", NOW.minusSeconds(5), null, List.of("general"));
        assertEquals(1, service.getAccountNotesByAccountId(accountId).size());

        service.createAccountNote(accountId, 7L, "second", NOW, null, List.of("general"));

        List<AccountNote> notes = service.getAccountNotesByAccountId(accountId);
        assertEquals(2, notes.size());
        assertEquals("second", notes.get(0).getText());
    }

    // ---- getAccountNotes ----

    @Test
    public void getAllIncludesNotesOfEveryAccountNewestFirst() {
        note(accountId, 7L, "a-old", NOW.minusSeconds(30), "general");
        note(otherAccountId, 7L, "b-new", NOW, "general");
        note(accountId, 7L, "a-mid", NOW.minusSeconds(10), "general");

        assertEquals(List.of("b-new", "a-mid", "a-old"), texts(mine(service.getAccountNotes())));
    }

    @Test
    public void getAllDoesNotReturnNotesOfAccountsThatWereNeverUsed() {
        note(accountId, 7L, "only", NOW, "general");

        assertTrue(mine(service.getAccountNotes()).stream().noneMatch(n -> n.getAccountId() == otherAccountId));
    }

    @Test
    public void getAllReflectsNotesAddedAfterAPreviousCall() {
        assertTrue(mine(service.getAccountNotes()).isEmpty());

        note(accountId, 7L, "late", NOW, "general");

        assertEquals(List.of("late"), texts(mine(service.getAccountNotes())));
    }

    // ---- getAccountNotesByTag ----

    @Test
    public void getByTagReturnsEmptyListWhenNoTagsGiven() {
        note(accountId, 7L, "x", NOW, "general");

        assertTrue(service.getAccountNotesByTag().isEmpty());
        assertTrue(service.getAccountNotesByTag((String[]) null).isEmpty());
    }

    @Test
    public void getByTagMatchesNormalizedTagCaseInsensitively() {
        String tag = uniqueTag("fraud-review");
        note(accountId, 7L, "hit", NOW, tag);
        note(accountId, 7L, "miss", NOW.minusSeconds(1), "general");

        List<AccountNote> found = service.getAccountNotesByTag(" " + tag.toUpperCase().replace('-', '_') + " ");

        assertEquals(List.of("hit"), texts(mine(found)));
    }

    @Test
    public void getByTagReturnsNotesMatchingAnyOfTheTagsAcrossAccounts() {
        String first = uniqueTag("alpha");
        String second = uniqueTag("beta");
        note(accountId, 7L, "has-first", NOW.minusSeconds(20), first);
        note(otherAccountId, 7L, "has-second", NOW.minusSeconds(10), second);
        note(accountId, 7L, "has-neither", NOW, "general");

        List<AccountNote> found = service.getAccountNotesByTag(first, second);

        assertEquals(List.of("has-second", "has-first"), texts(mine(found)));
    }

    @Test
    public void getByTagReturnsNoteOnceWhenSeveralRequestedTagsMatchIt() {
        String first = uniqueTag("alpha");
        String second = uniqueTag("beta");
        note(accountId, 7L, "both", NOW, first, second);

        assertEquals(List.of("both"), texts(mine(service.getAccountNotesByTag(first, second, first))));
    }

    @Test
    public void getByTagReturnsEmptyListForUnknownTag() {
        assertTrue(mine(service.getAccountNotesByTag(uniqueTag("never-used"))).isEmpty());
    }

    @Test
    public void getByTagRejectsBlankOrNullTag() {
        for (String[] tags : new String[][] { { "  " }, { "---" }, { "general", null } }) {
            try {
                service.getAccountNotesByTag(tags);
                fail("Expected IllegalArgumentException for " + Arrays.toString(tags));
            } catch (IllegalArgumentException e) {
                assertEquals("Tag must contain a letter or number", e.getMessage());
            }
        }
    }

    // ---- searchAccountNotes ----

    private NoteSearch search(Long account, Long employee, Instant from, Instant to, TagMatch match,
            String... tags) {
        return new NoteSearch(account, employee, from, to, Arrays.asList(tags), match);
    }

    @Test
    public void searchWithoutCriteriaForAccountReturnsAllItsNotesNewestFirst() {
        note(accountId, 7L, "old", NOW.minusSeconds(5), "general");
        note(accountId, 7L, "new", NOW, "urgent");
        note(otherAccountId, 7L, "other", NOW, "general");

        List<AccountNote> found = service.searchAccountNotes(search(accountId, null, null, null, TagMatch.ANY));

        assertEquals(List.of("new", "old"), texts(found));
    }

    @Test
    public void searchNormalizesTagsBeforeMatching() {
        String tag = uniqueTag("customer-request");
        note(accountId, 7L, "hit", NOW, tag);

        List<AccountNote> found = service.searchAccountNotes(
                search(accountId, null, null, null, TagMatch.ANY, "  " + tag.toUpperCase() + "  "));

        assertEquals(List.of("hit"), texts(found));
    }

    @Test
    public void searchAllRequiresEveryTagWhileAnyRequiresOne() {
        String a = uniqueTag("a");
        String b = uniqueTag("b");
        note(accountId, 7L, "both", NOW, a, b);
        note(accountId, 7L, "only-a", NOW.minusSeconds(1), a);

        assertEquals(List.of("both"),
                texts(service.searchAccountNotes(search(accountId, null, null, null, TagMatch.ALL, a, b))));
        assertEquals(List.of("both", "only-a"),
                texts(service.searchAccountNotes(search(accountId, null, null, null, TagMatch.ANY, a, b))));
    }

    @Test
    public void searchAllTreatsDuplicateTagsAsOne() {
        String a = uniqueTag("a");
        note(accountId, 7L, "hit", NOW, a);

        assertEquals(List.of("hit"), texts(service.searchAccountNotes(
                search(accountId, null, null, null, TagMatch.ALL, a, a.toUpperCase()))));
    }

    @Test
    public void searchFiltersByEmployee() {
        note(accountId, 7L, "by-7", NOW, "general");
        note(accountId, 8L, "by-8", NOW.minusSeconds(1), "general");

        assertEquals(List.of("by-8"),
                texts(service.searchAccountNotes(search(accountId, 8L, null, null, TagMatch.ANY))));
    }

    @Test
    public void searchDateRangeIsInclusiveOfFromAndExclusiveOfTo() {
        Instant from = NOW.minusSeconds(100);
        Instant to = NOW.minusSeconds(50);
        note(accountId, 7L, "before", from.minusMillis(1), "general");
        note(accountId, 7L, "at-from", from, "general");
        note(accountId, 7L, "inside", from.plusSeconds(10), "general");
        note(accountId, 7L, "at-to", to, "general");

        assertEquals(List.of("inside", "at-from"),
                texts(service.searchAccountNotes(search(accountId, null, from, to, TagMatch.ANY))));
    }

    @Test
    public void searchSupportsOpenEndedDateRanges() {
        note(accountId, 7L, "old", NOW.minusSeconds(100), "general");
        note(accountId, 7L, "new", NOW, "general");

        assertEquals(List.of("new"), texts(service.searchAccountNotes(
                search(accountId, null, NOW.minusSeconds(10), null, TagMatch.ANY))));
        assertEquals(List.of("old"), texts(service.searchAccountNotes(
                search(accountId, null, null, NOW.minusSeconds(10), TagMatch.ANY))));
    }

    @Test
    public void searchCombinesAllCriteria() {
        String tag = uniqueTag("wire");
        note(accountId, 7L, "match", NOW.minusSeconds(5), tag);
        note(accountId, 8L, "wrong-employee", NOW.minusSeconds(5), tag);
        note(accountId, 7L, "wrong-tag", NOW.minusSeconds(5), "general");
        note(accountId, 7L, "too-late", NOW.plusSeconds(60), tag);
        note(otherAccountId, 7L, "wrong-account", NOW.minusSeconds(5), tag);

        List<AccountNote> found = service.searchAccountNotes(
                search(accountId, 7L, NOW.minusSeconds(10), NOW, TagMatch.ALL, tag));

        assertEquals(List.of("match"), texts(found));
    }

    @Test
    public void searchReturnsEmptyListWhenNothingMatches() {
        note(accountId, 7L, "x", NOW, "general");

        assertTrue(service.searchAccountNotes(search(accountId, 999L, null, null, TagMatch.ANY)).isEmpty());
    }

    @Test
    public void searchRejectsInvalidTagAndNullSearch() {
        try {
            service.searchAccountNotes(search(accountId, null, null, null, TagMatch.ANY, "!!!"));
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals("Tag must contain a letter or number", e.getMessage());
        }
        try {
            service.searchAccountNotes(null);
            fail("Expected NullPointerException");
        } catch (NullPointerException expected) {
            // a search is required
        }
    }

    // ---- findDistinctTags ----

    @Test
    public void distinctTagsContainEachStoredTagOnceInNormalizedForm() {
        String a = uniqueTag("alpha");
        String b = uniqueTag("beta");
        note(accountId, 7L, "one", NOW, a.toUpperCase(), b);
        note(otherAccountId, 7L, "two", NOW, a, b);

        List<String> tags = service.findDistinctTags();

        assertEquals(1, Collections.frequency(tags, a));
        assertEquals(1, Collections.frequency(tags, b));
        assertFalse(tags.contains(a.toUpperCase()));
    }

    @Test
    public void distinctTagsAreSortedAndNeverBlank() {
        note(accountId, 7L, "one", NOW, uniqueTag("zeta"), uniqueTag("alpha"));

        List<String> tags = service.findDistinctTags();

        List<String> sorted = new ArrayList<>(tags);
        Collections.sort(sorted);
        assertEquals(sorted, tags);
        assertTrue(tags.stream().noneMatch(t -> t == null || t.isBlank()));
    }

    @Test
    public void distinctTagsPickUpTagsAddedLater() {
        String tag = uniqueTag("brand-new");
        assertFalse(service.findDistinctTags().contains(tag));

        note(accountId, 7L, "x", NOW, tag);

        assertTrue(service.findDistinctTags().contains(tag));
    }

    // ---- findOpenFlag ----

    @Test
    public void openFlagListsAccountWithUnresolvedSuspiciousNote() {
        note(accountId, 7L, "odd", NOW, "suspicious-activity");
        note(otherAccountId, 7L, "fine", NOW, "general");

        List<Long> open = service.findOpenFlag();

        assertTrue(open.contains(accountId));
        assertFalse(open.contains(otherAccountId));
        assertEquals(1, Collections.frequency(open, accountId));
    }

    @Test
    public void openFlagListsAccountOnceDespiteSeveralFlags() {
        note(accountId, 7L, "odd 1", NOW.minusSeconds(10), "suspicious-activity");
        note(accountId, 7L, "odd 2", NOW, "suspicious-activity");

        assertEquals(1, Collections.frequency(service.findOpenFlag(), accountId));
    }

    @Test
    public void openFlagExcludesAccountOnceResolvedAfterFlag() {
        note(accountId, 7L, "odd", NOW.minusSeconds(10), "suspicious-activity");
        note(accountId, 9L, "cleared", NOW, "resolved");

        assertFalse(service.findOpenFlag().contains(accountId));
    }

    @Test
    public void openFlagReopensWhenFlaggedAgainAfterResolution() {
        note(accountId, 7L, "odd", NOW.minusSeconds(20), "suspicious-activity");
        note(accountId, 9L, "cleared", NOW.minusSeconds(10), "resolved");
        note(accountId, 7L, "odd again", NOW, "suspicious-activity");

        assertTrue(service.findOpenFlag().contains(accountId));
    }

    @Test
    public void openFlagStaysOpenWhenResolutionIsOlderOrSimultaneous() {
        note(accountId, 9L, "early resolve", NOW.minusSeconds(10), "resolved");
        note(accountId, 7L, "odd", NOW, "suspicious-activity");
        note(otherAccountId, 7L, "odd", NOW, "suspicious-activity");
        note(otherAccountId, 9L, "same instant", NOW, "resolved");

        List<Long> open = service.findOpenFlag();

        assertTrue(open.contains(accountId));
        assertTrue(open.contains(otherAccountId));
    }

    @Test
    public void openFlagCountsNoteTaggedBothSuspiciousAndResolvedAsStillOpen() {
        note(accountId, 7L, "odd but resolved", NOW, "suspicious-activity", "resolved");

        assertTrue(service.findOpenFlag().contains(accountId));
    }

    @Test
    public void openFlagIgnoresResolvedNotesWithoutAFlag() {
        note(accountId, 9L, "cleared", NOW, "resolved");

        assertFalse(service.findOpenFlag().contains(accountId));
    }
}
