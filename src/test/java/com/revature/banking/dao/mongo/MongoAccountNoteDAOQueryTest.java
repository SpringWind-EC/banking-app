package com.revature.banking.dao.mongo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.revature.banking.MongoTestSupport;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.NoteSearch.TagMatch;

/**
 * Tests the query side of MongoAccountNoteDAO (get all, get by tag, search,
 * distinct tags, open flags),
 * index creation and DataAccessException wrapping. The collection is shared, so
 * assertions only look at
 * notes of the account IDs and unique tags created by each test.
 */
public class MongoAccountNoteDAOQueryTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    private static final String FLAG = AccountNote.SUSPICIOUS_ACTIVITY_TAG;

    private static MongoTestSupport mongo;

    private MongoAccountNoteDAO dao;
    private long accountA;
    private long accountB;
    private String tagA;
    private String tagB;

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
        accountA = mongo.newAccountId();
        accountB = mongo.newAccountId();
        tagA = "tag-a-" + accountA;
        tagB = "tag-b-" + accountA;
    }

    @AfterEach
    public void tearDown() {
        mongo.cleanUp();
    }

    private String save(long account, long employee, String text, Instant createdAt, String... tags) {
        return dao.createAccountNote(new AccountNote(account, employee, text, createdAt, null, Arrays.asList(tags)));
    }

    private static List<String> texts(List<AccountNote> notes) {
        return notes.stream().map(AccountNote::getText).collect(Collectors.toList());
    }

    private static List<String> textsOf(List<AccountNote> notes, long... accounts) {
        Set<Long> wanted = Arrays.stream(accounts).boxed().collect(Collectors.toSet());
        return notes.stream().filter(n -> wanted.contains(n.getAccountId())).map(AccountNote::getText)
                .collect(Collectors.toList());
    }

    private List<Long> openFlagsOf(long... accounts) {
        Set<Long> wanted = Arrays.stream(accounts).boxed().collect(Collectors.toSet());
        return dao.findOpenFlag().stream().filter(wanted::contains).collect(Collectors.toList());
    }

    private NoteSearch search(Long account, Long employee, Instant from, Instant to, List<String> tags,
            TagMatch match) {
        return new NoteSearch(account, employee, from, to, tags, match);
    }

    private static void assertDataAccessFailure(String message, Consumer<MongoAccountNoteDAO> call,
            MongoAccountNoteDAO unreachable) {
        try {
            call.accept(unreachable);
            fail("Expected DataAccessException");
        } catch (DataAccessException e) {
            assertEquals(message, e.getMessage());
            assertNotNull(e.getCause());
        }
    }

    // ---- getAccountNote ----

    @Test
    public void getAllReturnsNotesOfEveryAccountNewestFirst() {
        save(accountA, 7L, "a-old", NOW.minusSeconds(30), "general");
        save(accountB, 7L, "b-new", NOW, "general");
        save(accountA, 7L, "a-mid", NOW.minusSeconds(10), "general");

        List<AccountNote> notes = dao.getAccountNote();

        assertEquals(List.of("b-new", "a-mid", "a-old"), textsOf(notes, accountA, accountB));
    }

    @Test
    public void getAllIsSortedByCreatedAtDescendingOverall() {
        save(accountA, 7L, "x", NOW.minusSeconds(5), "general");
        save(accountB, 7L, "y", NOW.minusSeconds(1), "general");

        List<AccountNote> notes = dao.getAccountNote();

        for (int i = 1; i < notes.size(); i++) {
            assertFalse(notes.get(i - 1).getCreatedAt().isBefore(notes.get(i).getCreatedAt()));
        }
    }

    @Test
    public void getAllMapsEveryField() {
        dao.createAccountNote(new AccountNote(accountA, 9L, "full", NOW, 42L, List.of("one", FLAG)));

        AccountNote found = dao.getAccountNote().stream().filter(n -> n.getAccountId() == accountA).findFirst()
                .orElseThrow();

        assertEquals(9L, found.getEmployeeId());
        assertEquals("full", found.getText());
        assertEquals(NOW, found.getCreatedAt());
        assertEquals(Long.valueOf(42L), found.getRelatedTransactionId());
        assertEquals(List.of("one", FLAG), found.getTags());
        assertTrue(found.isFlag());
    }

    @Test
    public void getAllReadsNoteWithoutOptionalFields() {
        mongo.accountNotes().insertOne(new Document("accountId", accountA).append("employeeId", 7L)
                .append("text", "legacy").append("createdAt", Date.from(NOW)));

        AccountNote found = dao.getAccountNote().stream().filter(n -> n.getAccountId() == accountA).findFirst()
                .orElseThrow();

        assertTrue(found.getTags().isEmpty());
        assertNull(found.getRelatedTransactionId());
    }

    @Test
    public void getAllReturnsMutableListEachCall() {
        List<AccountNote> first = dao.getAccountNote();
        first.clear();

        save(accountA, 7L, "later", NOW, "general");

        assertTrue(textsOf(dao.getAccountNote(), accountA).contains("later"));
    }

    // ---- getAccountNoteByTag ----

    @Test
    public void getByTagWithNoTagsReturnsEmptyList() {
        save(accountA, 7L, "n", NOW, tagA);

        assertTrue(dao.getAccountNoteByTag().isEmpty());
    }

    @Test
    public void getByTagReturnsOnlyNotesWithTagNewestFirst() {
        save(accountA, 7L, "old", NOW.minusSeconds(20), tagA);
        save(accountB, 7L, "other-tag", NOW.minusSeconds(10), tagB);
        save(accountB, 7L, "new", NOW, tagA);

        assertEquals(List.of("new", "old"), texts(dao.getAccountNoteByTag(tagA)));
    }

    @Test
    public void getByTagReturnsNoteOnceWhenSeveralTagsMatch() {
        save(accountA, 7L, "both", NOW, tagA, tagB);

        assertEquals(List.of("both"), texts(dao.getAccountNoteByTag(tagA, tagB)));
    }

    @Test
    public void getByTagMatchesAnyOfSeveralTags() {
        save(accountA, 7L, "a", NOW, tagA);
        save(accountB, 7L, "b", NOW.minusSeconds(1), tagB);

        assertEquals(List.of("a", "b"), texts(dao.getAccountNoteByTag(tagA, tagB)));
    }

    @Test
    public void getByTagIsCaseSensitiveAndExact() {
        save(accountA, 7L, "n", NOW, tagA);

        assertTrue(dao.getAccountNoteByTag(tagA.toUpperCase()).isEmpty());
        assertTrue(dao.getAccountNoteByTag(tagA.substring(0, tagA.length() - 1)).isEmpty());
        assertTrue(dao.getAccountNoteByTag(tagA + "x").isEmpty());
    }

    @Test
    public void getByTagReturnsEmptyListForUnknownTag() {
        assertTrue(dao.getAccountNoteByTag("no-such-tag-" + accountA).isEmpty());
    }

    // ---- searchNotes ----

    @Test
    public void searchWithoutCriteriaReturnsEverythingNewestFirst() {
        save(accountA, 7L, "old", NOW.minusSeconds(5), "general");
        save(accountB, 7L, "new", NOW, "general");

        List<AccountNote> notes = dao.searchNotes(search(null, null, null, null, List.of(), TagMatch.ANY));

        assertEquals(List.of("new", "old"), textsOf(notes, accountA, accountB));
    }

    @Test
    public void searchFiltersByAccount() {
        save(accountA, 7L, "mine", NOW, "general");
        save(accountB, 7L, "theirs", NOW, "general");

        List<AccountNote> notes = dao.searchNotes(search(accountA, null, null, null, List.of(), TagMatch.ANY));

        assertEquals(List.of("mine"), texts(notes));
    }

    @Test
    public void searchFiltersByEmployee() {
        long employee = accountA;
        save(accountA, employee, "by employee", NOW, "general");
        save(accountA, employee + 1, "by someone else", NOW, "general");

        List<AccountNote> notes = dao.searchNotes(search(null, employee, null, null, List.of(), TagMatch.ANY));

        assertEquals(List.of("by employee"), texts(notes));
    }

    @Test
    public void searchDateRangeIncludesFromAndExcludesTo() {
        save(accountA, 7L, "before", NOW.minusSeconds(31), "general");
        save(accountA, 7L, "at-from", NOW.minusSeconds(30), "general");
        save(accountA, 7L, "inside", NOW.minusSeconds(15), "general");
        save(accountA, 7L, "at-to", NOW, "general");

        List<AccountNote> notes = dao.searchNotes(
                search(accountA, null, NOW.minusSeconds(30), NOW, List.of(), TagMatch.ANY));

        assertEquals(List.of("inside", "at-from"), texts(notes));
    }

    @Test
    public void searchSupportsOpenEndedDateRanges() {
        save(accountA, 7L, "old", NOW.minusSeconds(20), "general");
        save(accountA, 7L, "new", NOW, "general");

        assertEquals(List.of("new"), texts(dao.searchNotes(
                search(accountA, null, NOW.minusSeconds(10), null, List.of(), TagMatch.ANY))));
        assertEquals(List.of("old"), texts(dao.searchNotes(
                search(accountA, null, null, NOW.minusSeconds(10), List.of(), TagMatch.ANY))));
    }

    @Test
    public void searchWithEmptyOrReversedDateRangeReturnsNothing() {
        save(accountA, 7L, "n", NOW, "general");

        assertTrue(dao.searchNotes(search(accountA, null, NOW, NOW, List.of(), TagMatch.ANY)).isEmpty());
        assertTrue(dao.searchNotes(search(accountA, null, NOW.plusSeconds(1), NOW.minusSeconds(1), List.of(),
                TagMatch.ANY)).isEmpty());
    }

    @Test
    public void searchAnyMatchesNotesWithAtLeastOneTag() {
        save(accountA, 7L, "both", NOW, tagA, tagB);
        save(accountA, 7L, "only-a", NOW.minusSeconds(1), tagA);
        save(accountA, 7L, "neither", NOW.minusSeconds(2), "general");

        List<AccountNote> notes = dao.searchNotes(search(accountA, null, null, null, List.of(tagA, tagB),
                TagMatch.ANY));

        assertEquals(List.of("both", "only-a"), texts(notes));
    }

    @Test
    public void searchAllMatchesOnlyNotesWithEveryTag() {
        save(accountA, 7L, "both", NOW, tagA, tagB, "extra");
        save(accountA, 7L, "only-a", NOW.minusSeconds(1), tagA);

        List<AccountNote> notes = dao.searchNotes(search(accountA, null, null, null, List.of(tagA, tagB),
                TagMatch.ALL));

        assertEquals(List.of("both"), texts(notes));
    }

    @Test
    public void searchAllWithSingleTagBehavesLikeAny() {
        save(accountA, 7L, "a", NOW, tagA);

        assertEquals(List.of("a"), texts(dao.searchNotes(
                search(accountA, null, null, null, List.of(tagA), TagMatch.ALL))));
    }

    @Test
    public void searchTreatsEmptyTagListAsNoTagFilterForAllAndAny() {
        save(accountA, 7L, "n", NOW, tagA);

        assertEquals(List.of("n"), texts(dao.searchNotes(search(accountA, null, null, null, List.of(), TagMatch.ALL))));
        assertEquals(List.of("n"), texts(dao.searchNotes(search(accountA, null, null, null, List.of(), TagMatch.ANY))));
    }

    @Test
    public void searchTagsAreMatchedLiterallyAndCaseSensitively() {
        String special = "$set.*(" + accountA + ")";
        save(accountA, 7L, "special", NOW, special);

        assertEquals(List.of("special"), texts(dao.searchNotes(
                search(accountA, null, null, null, List.of(special), TagMatch.ANY))));
        assertTrue(dao.searchNotes(search(accountA, null, null, null, List.of(special.toUpperCase()),
                TagMatch.ANY)).isEmpty());
        assertTrue(dao.searchNotes(search(accountA, null, null, null, List.of(".*"), TagMatch.ANY)).isEmpty());
    }

    @Test
    public void searchCombinesAllCriteria() {
        long employee = accountA;
        save(accountA, employee, "match", NOW.minusSeconds(10), tagA, tagB);
        save(accountA, employee, "wrong-tag", NOW.minusSeconds(10), tagA);
        save(accountA, employee + 1, "wrong-employee", NOW.minusSeconds(10), tagA, tagB);
        save(accountB, employee, "wrong-account", NOW.minusSeconds(10), tagA, tagB);
        save(accountA, employee, "too-late", NOW, tagA, tagB);
        save(accountA, employee, "too-early", NOW.minusSeconds(100), tagA, tagB);

        List<AccountNote> notes = dao.searchNotes(search(accountA, employee, NOW.minusSeconds(60), NOW,
                List.of(tagA, tagB), TagMatch.ALL));

        assertEquals(List.of("match"), texts(notes));
    }

    @Test
    public void searchReturnsEmptyListWhenNothingMatches() {
        assertTrue(dao.searchNotes(search(accountA, null, null, null, List.of(), TagMatch.ANY)).isEmpty());
    }

    @Test
    public void searchRejectsNullSearch() {
        assertThrows(NullPointerException.class, () -> dao.searchNotes(null));
    }

    // ---- findDistinctTags ----

    @Test
    public void distinctTagsAreSortedAndUnique() {
        save(accountA, 7L, "n1", NOW, tagB, tagA);
        save(accountB, 7L, "n2", NOW, tagA);

        List<String> tags = dao.findDistinctTags();

        assertEquals(1L, tags.stream().filter(tagA::equals).count());
        assertTrue(tags.indexOf(tagA) < tags.indexOf(tagB));
        List<String> sorted = new ArrayList<>(tags);
        sorted.sort(String::compareTo);
        assertEquals(sorted, tags);
    }

    @Test
    public void distinctTagsOmitBlankValues() {
        mongo.accountNotes().insertOne(new Document("accountId", accountA).append("employeeId", 7L)
                .append("text", "blank tags").append("createdAt", Date.from(NOW))
                .append("tags", List.of("", "   ", tagA)));

        List<String> tags = dao.findDistinctTags();

        assertTrue(tags.contains(tagA));
        assertFalse(tags.contains(""));
        assertFalse(tags.contains("   "));
        assertFalse(tags.contains(null));
    }

    @Test
    public void distinctTagsIgnoreNotesWithoutTagsField() {
        mongo.accountNotes().insertOne(new Document("accountId", accountA).append("employeeId", 7L)
                .append("text", "legacy").append("createdAt", Date.from(NOW)));

        assertFalse(dao.findDistinctTags().contains(null));
    }

    @Test
    public void distinctTagsDropAfterLastNoteWithTagIsRemoved() {
        save(accountA, 7L, "n", NOW, tagA);
        assertTrue(dao.findDistinctTags().contains(tagA));

        mongo.cleanUp();

        assertFalse(dao.findDistinctTags().contains(tagA));
    }

    @Test
    public void distinctTagsAreNotNormalizedByTheDao() {
        String mixed = "Mixed Case " + accountA;
        save(accountA, 7L, "n", NOW, mixed);

        assertTrue(dao.findDistinctTags().contains(mixed));
    }

    // ---- findOpenFlag ----

    @Test
    public void openFlagIsAbsentWhenAccountHasNoFlag() {
        save(accountA, 7L, "plain", NOW, "general");

        assertTrue(openFlagsOf(accountA).isEmpty());
    }

    @Test
    public void openFlagListsFlaggedAccountOnce() {
        save(accountA, 7L, "f1", NOW.minusSeconds(2), FLAG);
        save(accountA, 7L, "f2", NOW.minusSeconds(1), FLAG);

        assertEquals(List.of(accountA), openFlagsOf(accountA));
    }

    @Test
    public void openFlagIgnoresResolvedNoteWithoutFlag() {
        save(accountA, 7L, "resolved", NOW, "resolved");

        assertTrue(openFlagsOf(accountA).isEmpty());
    }

    @Test
    public void openFlagClosesWhenResolvedAfterFlag() {
        save(accountA, 7L, "flag", NOW.minusSeconds(5), FLAG);
        save(accountA, 7L, "resolved", NOW.minusSeconds(1), "resolved");

        assertTrue(openFlagsOf(accountA).isEmpty());
    }

    @Test
    public void openFlagStaysOpenWhenResolutionIsOlderThanFlag() {
        save(accountA, 7L, "resolved", NOW.minusSeconds(5), "resolved");
        save(accountA, 7L, "flag", NOW.minusSeconds(1), FLAG);

        assertEquals(List.of(accountA), openFlagsOf(accountA));
    }

    @Test
    public void openFlagStaysOpenWhenResolutionHasSameTimestampAsFlag() {
        save(accountA, 7L, "flag", NOW, FLAG);
        save(accountA, 7L, "resolved", NOW, "resolved");

        assertEquals(List.of(accountA), openFlagsOf(accountA));
    }

    @Test
    public void openFlagStaysOpenForNoteTaggedBothFlagAndResolved() {
        save(accountA, 7L, "both", NOW, FLAG, "resolved");

        assertEquals(List.of(accountA), openFlagsOf(accountA));
    }

    @Test
    public void openFlagUsesLatestFlagAndLatestResolution() {
        save(accountA, 7L, "flag 1", NOW.minusSeconds(40), FLAG);
        save(accountA, 7L, "resolved 1", NOW.minusSeconds(30), "resolved");
        save(accountA, 7L, "flag 2", NOW.minusSeconds(20), FLAG);
        assertEquals(List.of(accountA), openFlagsOf(accountA));

        save(accountA, 7L, "resolved 2", NOW.minusSeconds(10), "resolved");
        assertTrue(openFlagsOf(accountA).isEmpty());
    }

    @Test
    public void openFlagTracksAccountsIndependently() {
        save(accountA, 7L, "a flag", NOW.minusSeconds(5), FLAG);
        save(accountA, 7L, "a resolved", NOW.minusSeconds(1), "resolved");
        save(accountB, 7L, "b flag", NOW.minusSeconds(3), FLAG);

        assertEquals(List.of(accountB), openFlagsOf(accountA, accountB));
    }

    @Test
    public void openFlagListsAccountsWithNewestFlagFirst() {
        save(accountA, 7L, "older flag", NOW.minusSeconds(10), FLAG);
        save(accountB, 7L, "newer flag", NOW, FLAG);

        assertEquals(List.of(accountB, accountA), openFlagsOf(accountA, accountB));
    }

    // ---- ensureIndexes ----

    @Test
    public void ensureIndexesCreatesTagAndAccountHistoryIndexesAndIsRepeatable() {
        dao.ensureIndexes();
        dao.ensureIndexes();

        List<Document> keys = mongo.accountNotes().listIndexes().into(new ArrayList<>()).stream()
                .map(index -> index.get("key", Document.class))
                .toList();
        assertTrue(keys.contains(new Document("tags", 1)));
        assertTrue(keys.contains(new Document("accountId", 1).append("createdAt", -1)));
    }

    // ---- DataAccessException wrapping ----

    @Test
    public void everyDaoOperationWrapsDriverFailuresInDataAccessException() {
        try (MongoClient broken = MongoClients.create(
                "mongodb://localhost:1/?serverSelectionTimeoutMS=300&connectTimeoutMS=300")) {
            MongoAccountNoteDAO unreachable = new MongoAccountNoteDAO(broken.getDatabase("unreachable"));
            AccountNote note = new AccountNote(accountA, 7L, "n", NOW, null, List.of("general"));
            NoteSearch any = search(null, null, null, null, List.of(), TagMatch.ANY);

            assertDataAccessFailure("Failed to create account note", d -> d.createAccountNote(note), unreachable);
            assertDataAccessFailure("Failed to retrieve account notes", MongoAccountNoteDAO::getAccountNote,
                    unreachable);
            assertDataAccessFailure("Failed to retrieve account note", d -> d.getAccountNoteById(accountA),
                    unreachable);
            assertDataAccessFailure("Failed to search account notes", d -> d.getAccountNoteByTag("general"),
                    unreachable);
            assertDataAccessFailure("Failed to search account notes", d -> d.searchNotes(any), unreachable);
            assertDataAccessFailure("Failed to list note tags", MongoAccountNoteDAO::findDistinctTags, unreachable);
            assertDataAccessFailure("Failed to search account notes", MongoAccountNoteDAO::findOpenFlag,
                    unreachable);
        }
    }
}
