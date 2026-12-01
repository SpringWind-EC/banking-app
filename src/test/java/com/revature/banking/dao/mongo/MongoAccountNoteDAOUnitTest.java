package com.revature.banking.dao.mongo;

import static com.revature.banking.dao.mongo.MongoDaoTestSupport.stubFindResults;
import static com.revature.banking.model.AccountNote.RESOLVED_TAG;
import static com.revature.banking.model.AccountNote.SUSPICIOUS_ACTIVITY_TAG;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

import org.bson.BsonDocument;
import org.bson.BsonObjectId;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mongodb.MongoException;
import com.mongodb.client.DistinctIterable;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.MongoIterable;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.result.InsertOneResult;
import com.revature.banking.dao.ActivityLogDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.exception.NoteAuditException;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.NoteSearch.TagMatch;

@ExtendWith(MockitoExtension.class)
class MongoAccountNoteDAOUnitTest {

    private static final Instant CREATED_AT = Instant.parse("2026-01-15T10:00:00Z");

    @Mock
    private MongoDatabase database;

    @Mock
    private MongoCollection<Document> accountNotes;

    @Mock
    private ActivityLogDAO activityLogDAO;

    @Mock
    private FindIterable<Document> foundDocuments;

    @Mock
    private MongoIterable<AccountNote> mappedNotes;

    @Mock
    private DistinctIterable<String> distinctTags;

    @Captor
    private ArgumentCaptor<Bson> bsonArgument;

    private MongoAccountNoteDAO dao;

    @BeforeEach
    void setUp() {
        when(database.getCollection("accountNotes")).thenReturn(accountNotes);
        dao = new MongoAccountNoteDAO(database, activityLogDAO);
    }

    @Test
    void createsNoteAndRecordsAuditWithReturnedId() {
        ObjectId noteId = new ObjectId("64b7f0c2e4b0a1a2b3c4d5e6");
        Instant createdAt = Instant.parse("2026-01-15T10:00:00Z");
        List<String> tags = List.of("wire-review");
        AccountNote note = new AccountNote(101L, 7L, "Reviewed wire", createdAt, 42L, tags);
        when(accountNotes.insertOne(any(Document.class)))
                .thenReturn(InsertOneResult.acknowledged(new BsonObjectId(noteId)));

        String savedId = dao.createAccountNote(note);

        assertEquals(noteId.toHexString(), savedId);
        verify(accountNotes).insertOne(new Document("accountId", 101L)
                .append("employeeId", 7L)
                .append("text", "Reviewed wire")
                .append("createdAt", createdAt)
                .append("tags", tags)
                .append("relatedTransactionId", 42L));

        ArgumentCaptor<ActivityLog> audit = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogDAO).createAcctivityLog(audit.capture());
        ActivityLog log = audit.getValue();
        assertEquals(Action.CREATING_NOTES, log.getActionType());
        assertEquals(101L, log.getAccountId());
        assertEquals(7L, log.getEmployeeId());
        assertNull(log.getCustomerId());
        assertEquals("Created account note " + savedId, log.getDetails());
    }

    @Test

    void omitsRelatedTransactionIdWhenAbsent() {
        ObjectId noteId = new ObjectId("64b7f0c2e4b0a1a2b3c4d5e6");
        Instant createdAt = Instant.parse("2026-01-15T10:00:00Z");
        List<String> tags = List.of("wire-review");
        AccountNote note = new AccountNote(101L, 7L, "Reviewed wire", createdAt, null, tags);

        when(accountNotes.insertOne(any(Document.class)))
                .thenReturn(InsertOneResult.acknowledged(new BsonObjectId(noteId)));
        String savedId = dao.createAccountNote(note);
        assertEquals(noteId.toHexString(), savedId);
        verify(accountNotes).insertOne(new Document("accountId", 101L)
                .append("employeeId", 7L)
                .append("text", "Reviewed wire")
                .append("createdAt", createdAt)
                .append("tags", tags));

        ArgumentCaptor<ActivityLog> audit = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogDAO).createAcctivityLog(audit.capture());
        ActivityLog log = audit.getValue();
        assertEquals(Action.CREATING_NOTES, log.getActionType());
        assertEquals(101L, log.getAccountId());
        assertEquals(7L, log.getEmployeeId());
        assertNull(log.getCustomerId());
        assertEquals("Created account note " + savedId, log.getDetails());

    }

    @Test
    void rejectsEmptyTagsBeforeWritingNoteOrAudit() {
        Instant createdAt = Instant.parse("2026-01-15T10:00:00Z");
        AccountNote note = new AccountNote(101L, 7L, "Reviewed wire", createdAt, null, List.of());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> dao.createAccountNote(note));

        assertEquals("At least one tag is required", exception.getMessage());
        verifyNoInteractions(accountNotes, activityLogDAO);
    }

    @Test
    void wrapsNoteInsertFailureAndSkipsAudit() {
        Instant createdAt = Instant.parse("2026-01-15T10:00:00Z");
        AccountNote note = new AccountNote(101L, 7L, "Reviewed wire", createdAt, null, List.of("wire-review"));
        MongoException insertFailure = new MongoException("Note insert failed");
        when(accountNotes.insertOne(any(Document.class))).thenThrow(insertFailure);

        DataAccessException exception = assertThrowsExactly(DataAccessException.class,
                () -> dao.createAccountNote(note));

        assertEquals("Failed to create account note", exception.getMessage());
        assertSame(insertFailure, exception.getCause());
        verifyNoInteractions(activityLogDAO);
    }

    @Test
    void preservesSavedNoteIdWhenAuditWriteFails() {
        ObjectId noteId = new ObjectId("64b7f0c2e4b0a1a2b3c4d5e6");
        AccountNote note = new AccountNote(101L, 7L, "Reviewed wire", CREATED_AT, null, List.of("wire-review"));
        DataAccessException auditFailure = new DataAccessException(
                "Audit write failed", new MongoException("Unavailable"));
        when(accountNotes.insertOne(any(Document.class)))
                .thenReturn(InsertOneResult.acknowledged(new BsonObjectId(noteId)));
        when(activityLogDAO.createAcctivityLog(any(ActivityLog.class))).thenThrow(auditFailure);

        NoteAuditException exception = assertThrowsExactly(NoteAuditException.class, () -> dao.createAccountNote(note));

        assertEquals(noteId.toHexString(), exception.getNoteId());
        assertSame(auditFailure, exception.getCause());
        InOrder writes = inOrder(accountNotes, activityLogDAO);
        writes.verify(accountNotes).insertOne(any(Document.class));
        writes.verify(activityLogDAO).createAcctivityLog(any(ActivityLog.class));
        writes.verifyNoMoreInteractions();
    }

    @Test
    void readsNotesNewestFirstAndMapsOptionalFields() {
        Instant newerTime = CREATED_AT.plusSeconds(60);
        Document newer = noteDocument(101L, newerTime, "Reviewed wire")
                .append("relatedTransactionId", 42L)
                .append("tags", List.of("wire-review"));
        Document older = noteDocument(102L, CREATED_AT, "Older note");
        when(accountNotes.find()).thenReturn(foundDocuments);
        stubFindResults(foundDocuments, mappedNotes, List.of(newer, older));

        List<AccountNote> notes = dao.getAccountNote();

        verify(foundDocuments).sort(Sorts.descending("createdAt"));
        assertEquals(List.of("Reviewed wire", "Older note"), notes.stream().map(AccountNote::getText).toList());
        AccountNote latest = notes.getFirst();
        assertEquals(101L, latest.getAccountId());
        assertEquals(7L, latest.getEmployeeId());
        assertEquals(newerTime, latest.getCreatedAt());
        assertEquals(42L, latest.getRelatedTransactionId());
        assertEquals(List.of("wire-review"), latest.getTags());
        assertNull(notes.getLast().getRelatedTransactionId());
        assertTrue(notes.getLast().getTags().isEmpty());
    }

    @Test
    void filtersNotesByAccountId() {
        when(accountNotes.find(any(Bson.class))).thenReturn(foundDocuments);
        stubFindResults(foundDocuments, mappedNotes, List.of(noteDocument(101L, CREATED_AT, "Account note")));

        List<AccountNote> notes = dao.getAccountNoteById(101L);

        verify(accountNotes).find(bsonArgument.capture());
        assertEquals(new Document("accountId", 101L).toBsonDocument(), bsonArgument.getValue().toBsonDocument());
        verify(foundDocuments).sort(Sorts.descending("createdAt"));
        assertEquals(List.of(101L), notes.stream().map(AccountNote::getAccountId).toList());
    }

    @Test
    void returnsEmptyListWithoutQueryingWhenNoTagsAreRequested() {
        assertTrue(dao.getAccountNoteByTag().isEmpty());
        verifyNoInteractions(accountNotes);
    }

    @ParameterizedTest
    @CsvSource({ "ANY, $in", "ALL, $all" })
    void searchesByAnyTagOrAllTagsAccordingToMatchMode(TagMatch mode, String operator) {
        List<String> tags = List.of("wire-review", "follow-up");
        when(accountNotes.find(any(Bson.class))).thenReturn(foundDocuments);
        stubFindResults(foundDocuments, mappedNotes, List.of());

        dao.searchNotes(new NoteSearch(null, null, null, null, tags, mode));

        verify(accountNotes).find(bsonArgument.capture());
        Document expected = new Document("$and", List.of(new Document("tags", new Document(operator, tags))));
        assertEquals(expected.toBsonDocument(), bsonArgument.getValue().toBsonDocument());
    }

    @Test
    void combinesAccountEmployeeAndDateFiltersWithTagFilter() {
        Instant end = CREATED_AT.plusSeconds(60);
        List<String> tags = List.of("wire-review");
        when(accountNotes.find(any(Bson.class))).thenReturn(foundDocuments);
        stubFindResults(foundDocuments, mappedNotes, List.of());

        dao.searchNotes(new NoteSearch(101L, 7L, CREATED_AT, end, tags, TagMatch.ALL));

        verify(accountNotes).find(bsonArgument.capture());
        Document expected = new Document("$and", List.of(
                new Document("accountId", 101L),
                new Document("employeeId", 7L),
                new Document("createdAt", new Document("$gte", Date.from(CREATED_AT))),
                new Document("createdAt", new Document("$lt", Date.from(end))),
                new Document("tags", new Document("$all", tags))));
        assertEquals(expected.toBsonDocument(), bsonArgument.getValue().toBsonDocument());
    }

    @Test
    void wrapsSearchFailureAsDataAccessException() {
        MongoException failure = new MongoException("Search failed");
        when(accountNotes.find(any(Bson.class))).thenThrow(failure);
        NoteSearch search = new NoteSearch(101L, null, null, null, List.of(), TagMatch.ANY);

        DataAccessException exception = assertThrowsExactly(DataAccessException.class, () -> dao.searchNotes(search));

        assertEquals("Failed to search account notes", exception.getMessage());
        assertSame(failure, exception.getCause());
    }

    @Test
    void sortsDistinctTagsAndFiltersOutNullAndBlankValues() {
        when(accountNotes.distinct("tags", String.class)).thenReturn(distinctTags);
        when(distinctTags.into(any()))
                .thenReturn(new ArrayList<>(Arrays.asList("wire-review", "", null, "  ", "follow-up")));

        assertEquals(List.of("follow-up", "wire-review"), dao.findDistinctTags());
    }

    private static Document noteDocument(long accountId, Instant createdAt, String text) {
        return new Document("accountId", accountId)
                .append("employeeId", 7L)
                .append("text", text)
                .append("createdAt", Date.from(createdAt));
    }
}
