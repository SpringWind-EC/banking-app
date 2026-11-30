package com.revature.banking.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.revature.banking.dao.AccountNoteDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.NoteSearch.TagMatch;

/**
 * Database-free tests of AccountNoteService: validation, tag normalization and
 * delegation,
 * verified against a recording fake DAO.
 */
public class AccountNoteServiceUnitTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final String TEXT = "Customer called about a pending wire.";

    private FakeDAO dao;
    private AccountNoteService service;

    @BeforeEach
    public void setUp() {
        dao = new FakeDAO();
        service = new AccountNoteService(dao);
    }

    private static final class FakeDAO implements AccountNoteDAO {
        int calls;
        AccountNote created;
        Long requestedId;
        String[] requestedTags;
        NoteSearch searched;
        String createdId = "64b7f0c2e4b0a1a2b3c4d5e6";
        List<AccountNote> notes = new ArrayList<>();
        List<String> distinctTags = List.of("a", "b");
        List<Long> openFlags = List.of(10L, 20L);
        RuntimeException failure;

        private void record() {
            calls++;
            if (failure != null) {
                throw failure;
            }
        }

        @Override
        public String createAccountNote(AccountNote accountNote) {
            record();
            created = accountNote;
            return createdId;
        }

        @Override
        public List<AccountNote> getAccountNote() {
            record();
            return notes;
        }

        @Override
        public List<AccountNote> getAccountNoteById(Long id) {
            record();
            requestedId = id;
            return notes;
        }

        @Override
        public List<AccountNote> getAccountNoteByTag(String... tags) {
            record();
            requestedTags = tags;
            return notes;
        }

        @Override
        public List<AccountNote> searchNotes(NoteSearch search) {
            record();
            searched = search;
            return notes;
        }

        @Override
        public List<String> findDistinctTags() {
            record();
            return distinctTags;
        }

        @Override
        public List<Long> findOpenFlag() {
            record();
            return openFlags;
        }
    }

    private void assertIllegalArgument(Runnable call, String expectedMessage) {
        try {
            call.run();
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals(expectedMessage, e.getMessage());
        }
        assertEquals(0, dao.calls, "DAO must not be reached for rejected input");
    }

    private NoteSearch search(List<String> tags, TagMatch match) {
        return new NoteSearch(5L, 7L, NOW.minusSeconds(60), NOW, tags, match);
    }

    // ---- createAccountNote ----

    @Test
    public void createPassesAllFieldsToDaoAndReturnsItsId() {
        String id = service.createAccountNote(1L, 2L, TEXT, NOW, 3L, List.of("wire-transfer"));

        assertEquals(dao.createdId, id);
        assertEquals(1L, dao.created.getAccountId());
        assertEquals(2L, dao.created.getEmployeeId());
        assertEquals(TEXT, dao.created.getText());
        assertEquals(NOW, dao.created.getCreatedAt());
        assertEquals(Long.valueOf(3L), dao.created.getRelatedTransactionId());
        assertEquals(List.of("wire-transfer"), dao.created.getTags());
        assertEquals(1, dao.calls);
    }

    @Test
    public void createPassesNullTransactionIdThrough() {
        service.createAccountNote(1L, 2L, TEXT, NOW, null, List.of("general"));

        assertNull(dao.created.getRelatedTransactionId());
    }

    @Test
    public void createNormalizesDeduplicatesAndKeepsFirstSeenOrderOfTags() {
        service.createAccountNote(1L, 2L, TEXT, NOW, null,
                List.of(" Customer Request ", "FRAUD_REVIEW", "customer-request", "--Fraud  Review--"));

        assertEquals(List.of("customer-request", "fraud-review"), dao.created.getTags());
    }

    @Test
    public void createNormalizesTagPunctuationWhitespaceAndUnicode() {
        service.createAccountNote(1L, 2L, TEXT, NOW, null,
                List.of("a.b/c", "x   y", "\u00c9T\u00c9", "Tag#1!", "  --a--  "));

        assertEquals(List.of("a-b-c", "x-y", "\u00e9t\u00e9", "tag-1", "a"), dao.created.getTags());
    }

    @Test
    public void createFlagsNoteWhenTagNormalizesToSuspiciousActivity() {
        service.createAccountNote(1L, 2L, TEXT, NOW, null, List.of("Suspicious Activity"));

        assertTrue(dao.created.isFlag());
    }

    @Test
    public void createDoesNotChangeCallerTagList() {
        List<String> tags = new ArrayList<>(List.of(" Urgent ", "urgent"));

        service.createAccountNote(1L, 2L, TEXT, NOW, null, tags);

        assertEquals(List.of(" Urgent ", "urgent"), tags);
    }

    @Test
    public void createDoesNotTrimOrAlterText() {
        String text = "  padded \n text  ";

        service.createAccountNote(1L, 2L, text, NOW, null, List.of("general"));

        assertSame(text, dao.created.getText());
    }

    @Test
    public void createRejectsNonPositiveAccountIds() {
        for (long id : new long[] { 0, -1, Long.MIN_VALUE }) {
            assertIllegalArgument(() -> service.createAccountNote(id, 2L, TEXT, NOW, null, List.of("g")),
                    "Invalid account ID: " + id);
        }
    }

    @Test
    public void createRejectsNonPositiveEmployeeIds() {
        for (long id : new long[] { 0, -1, Long.MIN_VALUE }) {
            assertIllegalArgument(() -> service.createAccountNote(1L, id, TEXT, NOW, null, List.of("g")),
                    "Invalid employee ID: " + id);
        }
    }

    @Test
    public void createRejectsNullEmptyAndBlankText() {
        for (String text : new String[] { null, "", "   ", "\t\r\n" }) {
            assertIllegalArgument(() -> service.createAccountNote(1L, 2L, text, NOW, null, List.of("g")),
                    "Text cannot be null or empty");
        }
    }

    @Test
    public void createRejectsNullCreatedAt() {
        assertIllegalArgument(() -> service.createAccountNote(1L, 2L, TEXT, null, null, List.of("g")),
                "CreatedAt cannot be null");
    }

    @Test
    public void createRejectsNullOrEmptyTagList() {
        assertIllegalArgument(() -> service.createAccountNote(1L, 2L, TEXT, NOW, null, null),
                "At least one tag is required");
        assertIllegalArgument(() -> service.createAccountNote(1L, 2L, TEXT, NOW, null, List.of()),
                "At least one tag is required");
    }

    @Test
    public void createRejectsTagsWithoutLettersOrDigits() {
        for (List<String> tags : List.of(List.of(""), List.of("   "), List.of("-_-"), List.of("g", "!!"),
                Collections.singletonList((String) null))) {
            assertIllegalArgument(() -> service.createAccountNote(1L, 2L, TEXT, NOW, null, tags),
                    "Tag must contain a letter or number");
        }
    }

    @Test
    public void createReportsFirstFailingArgumentInDeclarationOrder() {
        assertIllegalArgument(() -> service.createAccountNote(0, 0, null, null, null, null),
                "Invalid account ID: 0");
        assertIllegalArgument(() -> service.createAccountNote(1, 0, null, null, null, null),
                "Invalid employee ID: 0");
        assertIllegalArgument(() -> service.createAccountNote(1, 1, null, null, null, null),
                "Text cannot be null or empty");
        assertIllegalArgument(() -> service.createAccountNote(1, 1, TEXT, null, null, null),
                "CreatedAt cannot be null");
        assertIllegalArgument(() -> service.createAccountNote(1, 1, TEXT, NOW, null, null),
                "At least one tag is required");
    }

    @Test
    public void createPropagatesDaoFailure() {
        dao.failure = new DataAccessException("Failed to create account note", new RuntimeException("boom"));

        try {
            service.createAccountNote(1L, 2L, TEXT, NOW, null, List.of("g"));
            fail("Expected DataAccessException");
        } catch (DataAccessException e) {
            assertSame(dao.failure, e);
        }
    }

    // ---- getAccountNotes ----

    @Test
    public void getAccountNotesReturnsDaoResult() {
        dao.notes = List.of(new AccountNote(1L, 2L, TEXT, NOW, null, List.of("g")));

        assertSame(dao.notes, service.getAccountNotes());
        assertEquals(1, dao.calls);
    }

    @Test
    public void getAccountNotesReturnsEmptyListWhenDaoHasNone() {
        assertTrue(service.getAccountNotes().isEmpty());
    }

    @Test
    public void getAccountNotesPropagatesDaoFailure() {
        dao.failure = new DataAccessException("Failed to retrieve account notes", null);

        try {
            service.getAccountNotes();
            fail("Expected DataAccessException");
        } catch (DataAccessException e) {
            assertSame(dao.failure, e);
        }
    }

    // ---- getAccountNotesByAccountId ----

    @Test
    public void getByAccountIdDelegatesToDao() {
        dao.notes = List.of(new AccountNote(9L, 2L, TEXT, NOW, null, List.of("g")));

        assertSame(dao.notes, service.getAccountNotesByAccountId(9L));
        assertEquals(Long.valueOf(9L), dao.requestedId);
    }

    @Test
    public void getByAccountIdAcceptsBoundaryValues() {
        service.getAccountNotesByAccountId(1L);
        assertEquals(Long.valueOf(1L), dao.requestedId);

        service.getAccountNotesByAccountId(Long.MAX_VALUE);
        assertEquals(Long.valueOf(Long.MAX_VALUE), dao.requestedId);
    }

    @Test
    public void getByAccountIdRejectsNonPositiveIds() {
        for (long id : new long[] { 0, -1, Long.MIN_VALUE }) {
            assertIllegalArgument(() -> service.getAccountNotesByAccountId(id), "Invalid account ID: " + id);
        }
    }

    // ---- getAccountNotesByTag ----

    @Test
    public void getByTagNormalizesAndDeduplicatesBeforeCallingDao() {
        dao.notes = List.of(new AccountNote(1L, 2L, TEXT, NOW, null, List.of("g")));

        assertSame(dao.notes, service.getAccountNotesByTag(" Fraud Review ", "fraud-review", "URGENT"));
        assertArrayEquals(new String[] { "fraud-review", "urgent" }, dao.requestedTags);
    }

    @Test
    public void getByTagReturnsEmptyListWithoutCallingDaoWhenNoTags() {
        assertTrue(service.getAccountNotesByTag().isEmpty());
        assertTrue(service.getAccountNotesByTag((String[]) null).isEmpty());
        assertEquals(0, dao.calls);
    }

    @Test
    public void getByTagReturnedEmptyListIsImmutable() {
        try {
            service.getAccountNotesByTag().add(new AccountNote(1L, 2L, TEXT, NOW, null, List.of("g")));
            fail("Expected UnsupportedOperationException");
        } catch (UnsupportedOperationException expected) {
            // shared empty result must not be modifiable
        }
    }

    @Test
    public void getByTagRejectsInvalidTagsWithoutCallingDao() {
        assertIllegalArgument(() -> service.getAccountNotesByTag("ok", " "), "Tag must contain a letter or number");
        assertIllegalArgument(() -> service.getAccountNotesByTag("ok", null), "Tag must contain a letter or number");
        assertIllegalArgument(() -> service.getAccountNotesByTag("???"), "Tag must contain a letter or number");
    }

    @Test
    public void getByTagAcceptsSingleTag() {
        service.getAccountNotesByTag("Resolved");

        assertArrayEquals(new String[] { "resolved" }, dao.requestedTags);
    }

    // ---- searchAccountNotes ----

    @Test
    public void searchNormalizesTagsAndKeepsEveryOtherCriterion() {
        dao.notes = List.of(new AccountNote(5L, 7L, TEXT, NOW, null, List.of("g")));
        NoteSearch input = search(List.of(" Customer Request ", "customer-request", "URGENT"), TagMatch.ALL);

        assertSame(dao.notes, service.searchAccountNotes(input));

        NoteSearch passed = dao.searched;
        assertEquals(Long.valueOf(5L), passed.accountId());
        assertEquals(Long.valueOf(7L), passed.employeeId());
        assertEquals(NOW.minusSeconds(60), passed.fromInclusive());
        assertEquals(NOW, passed.toExclusive());
        assertEquals(TagMatch.ALL, passed.match());
        assertEquals(List.of("customer-request", "urgent"), passed.tags());
    }

    @Test
    public void searchKeepsNullOptionalCriteria() {
        service.searchAccountNotes(new NoteSearch(null, null, null, null, List.of(), TagMatch.ANY));

        assertNull(dao.searched.accountId());
        assertNull(dao.searched.employeeId());
        assertNull(dao.searched.fromInclusive());
        assertNull(dao.searched.toExclusive());
        assertTrue(dao.searched.tags().isEmpty());
        assertEquals(TagMatch.ANY, dao.searched.match());
    }

    @Test
    public void searchDoesNotMutateTheCallersSearch() {
        NoteSearch input = search(List.of(" A B "), TagMatch.ANY);

        service.searchAccountNotes(input);

        assertEquals(List.of(" A B "), input.tags());
    }

    @Test
    public void searchRejectsInvalidTagWithoutCallingDao() {
        assertIllegalArgument(() -> service.searchAccountNotes(search(List.of("ok", "--"), TagMatch.ANY)),
                "Tag must contain a letter or number");
    }

    @Test
    public void searchRejectsNullSearch() {
        try {
            service.searchAccountNotes(null);
            fail("Expected NullPointerException");
        } catch (NullPointerException expected) {
            assertEquals(0, dao.calls);
        }
    }

    @Test
    public void searchPropagatesDaoFailure() {
        dao.failure = new DataAccessException("Failed to search account notes", null);

        try {
            service.searchAccountNotes(search(List.of("g"), TagMatch.ANY));
            fail("Expected DataAccessException");
        } catch (DataAccessException e) {
            assertSame(dao.failure, e);
        }
    }

    // ---- findDistinctTags / findOpenFlag ----

    @Test
    public void findDistinctTagsReturnsDaoResult() {
        assertSame(dao.distinctTags, service.findDistinctTags());
    }

    @Test
    public void findDistinctTagsReturnsEmptyListWhenNoTagsExist() {
        dao.distinctTags = List.of();

        assertTrue(service.findDistinctTags().isEmpty());
    }

    @Test
    public void findOpenFlagReturnsDaoResult() {
        assertEquals(Arrays.asList(10L, 20L), service.findOpenFlag());
    }

    @Test
    public void findOpenFlagReturnsEmptyListWhenNoFlagsAreOpen() {
        dao.openFlags = List.of();

        assertTrue(service.findOpenFlag().isEmpty());
    }

    @Test
    public void findMethodsPropagateDaoFailure() {
        dao.failure = new DataAccessException("Failed to list note tags", null);

        try {
            service.findDistinctTags();
            fail("Expected DataAccessException");
        } catch (DataAccessException e) {
            assertSame(dao.failure, e);
        }
        try {
            service.findOpenFlag();
            fail("Expected DataAccessException");
        } catch (DataAccessException e) {
            assertSame(dao.failure, e);
        }
    }
}
