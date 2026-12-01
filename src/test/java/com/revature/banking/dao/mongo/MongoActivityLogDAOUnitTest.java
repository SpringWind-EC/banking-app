package com.revature.banking.dao.mongo;

import static com.revature.banking.dao.mongo.MongoDaoTestSupport.stubFindResults;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.stream.Stream;

import org.bson.BsonDocument;
import org.bson.BsonObjectId;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mongodb.MongoException;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.MongoIterable;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.result.InsertOneResult;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.LogSearch;

@ExtendWith(MockitoExtension.class)
class MongoActivityLogDAOUnitTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-01-15T10:00:00Z");

    @Mock
    private MongoDatabase database;

    @Mock
    private MongoCollection<Document> activityLogs;

    @Mock
    private FindIterable<Document> foundDocuments;

    @Mock
    private MongoIterable<ActivityLog> mappedLogs;

    @Captor
    private ArgumentCaptor<Bson> bsonArgument;

    private MongoActivityLogDAO dao;

    @BeforeEach
    void setUp() {
        when(database.getCollection("activityLogs")).thenReturn(activityLogs);
        dao = new MongoActivityLogDAO(database);
    }

    @Test
    void storesActivityLogAndReturnsHexObjectId() {
        ObjectId logId = new ObjectId("64b7f0c2e4b0a1a2b3c4d5e7");
        ActivityLog log = new ActivityLog(7L, Action.FREEZING, 101L, 22L, OCCURRED_AT, "Froze account");
        stubLogInsert(logId);

        String savedId = dao.createAcctivityLog(log);

        assertEquals(logId.toHexString(), savedId);
        verify(activityLogs).insertOne(new Document("employeeId", 7L)
                .append("actionType", "FREEZING")
                .append("occurredAt", OCCURRED_AT)
                .append("details", "Froze account")
                .append("accountId", 101L)
                .append("customerId", 22L)
                .append("_id", logId));
    }

    @Test
    void omitsAbsentAccountOrCustomerIdWhenStoringLog() {
        stubLogInsert(new ObjectId("64b7f0c2e4b0a1a2b3c4d5e7"));
        ActivityLog accountLog = new ActivityLog(7L, Action.FREEZING, 101L, null, OCCURRED_AT, "Froze account");
        ActivityLog customerLog = new ActivityLog(
                7L, Action.VIEWING_CUSTOMER_ACCOUNTS, null, 22L, OCCURRED_AT, "Viewed accounts");

        dao.createAcctivityLog(accountLog);
        dao.createAcctivityLog(customerLog);

        ArgumentCaptor<Document> documents = ArgumentCaptor.forClass(Document.class);
        verify(activityLogs, times(2)).insertOne(documents.capture());
        Document accountDocument = documents.getAllValues().getFirst();
        Document customerDocument = documents.getAllValues().getLast();
        assertEquals(101L, accountDocument.getLong("accountId"));
        assertFalse(accountDocument.containsKey("customerId"));
        assertEquals(22L, customerDocument.getLong("customerId"));
        assertFalse(customerDocument.containsKey("accountId"));
    }

    @ParameterizedTest(name = "{index}: {1}")
    @MethodSource("invalidLogs")
    void rejectsInvalidLogsBeforeWriting(ActivityLog log, String expectedMessage) {
        IllegalArgumentException exception = assertThrowsExactly(IllegalArgumentException.class,
                () -> dao.createAcctivityLog(log));

        assertEquals(expectedMessage, exception.getMessage());
        verifyNoInteractions(activityLogs);
    }

    private static Stream<Arguments> invalidLogs() {
        return Stream.of(
                Arguments.of(null, "Activity log is required"),
                Arguments.of(new ActivityLog(null, Action.FREEZING, 101L, 22L, OCCURRED_AT, "Froze account"),
                        "Employee ID must be positive"),
                Arguments.of(new ActivityLog(0L, Action.FREEZING, 101L, 22L, OCCURRED_AT, "Froze account"),
                        "Employee ID must be positive"),
                Arguments.of(new ActivityLog(7L, null, 101L, 22L, OCCURRED_AT, "Froze account"),
                        "Action type is required"),
                Arguments.of(new ActivityLog(7L, Action.FREEZING, null, null, OCCURRED_AT, "Froze account"),
                        "An account ID or customer ID is required"),
                Arguments.of(new ActivityLog(7L, Action.FREEZING, 0L, 22L, OCCURRED_AT, "Froze account"),
                        "Account ID must be positive"),
                Arguments.of(new ActivityLog(7L, Action.FREEZING, 101L, -1L, OCCURRED_AT, "Froze account"),
                        "Customer ID must be positive"),
                Arguments.of(new ActivityLog(7L, Action.FREEZING, 101L, 22L, null, "Froze account"),
                        "Occurrence timestamp is required"),
                Arguments.of(new ActivityLog(7L, Action.FREEZING, 101L, 22L, OCCURRED_AT, null),
                        "Activity log details are required"),
                Arguments.of(new ActivityLog(7L, Action.FREEZING, 101L, 22L, OCCURRED_AT, " \t "),
                        "Activity log details are required"));
    }

    @Test
    void wrapsInsertFailureAsDataAccessException() {
        ActivityLog log = new ActivityLog(7L, Action.FREEZING, 101L, 22L, OCCURRED_AT, "Froze account");
        MongoException failure = new MongoException("Log insert failed");
        when(activityLogs.insertOne(any(Document.class))).thenThrow(failure);

        DataAccessException exception = assertThrowsExactly(DataAccessException.class,
                () -> dao.createAcctivityLog(log));

        assertEquals("Failed to create activity Log", exception.getMessage());
        assertSame(failure, exception.getCause());
    }

    @Test
    void searchesByEmployeeActionAccountAndCustomer() {
        when(activityLogs.find(any(Bson.class))).thenReturn(foundDocuments);
        stubFindResults(foundDocuments, mappedLogs, List.of());

        dao.searchLogs(new LogSearch(7L, Action.FREEZING, null, null, 101L, 22L));

        verify(activityLogs).find(bsonArgument.capture());
        Document expected = new Document("$and", List.of(
                new Document("employeeId", 7L),
                new Document("actionType", "FREEZING"),
                new Document("accountId", 101L),
                new Document("customerId", 22L)));
        assertEquals(expected.toBsonDocument(), bsonArgument.getValue().toBsonDocument());
    }

    @Test
    void searchesWithInclusiveStartAndExclusiveEnd() {
        Instant end = OCCURRED_AT.plusSeconds(60);
        when(activityLogs.find(any(Bson.class))).thenReturn(foundDocuments);
        stubFindResults(foundDocuments, mappedLogs, List.of());

        dao.searchLogs(new LogSearch(null, null, OCCURRED_AT, end, null, null));

        verify(activityLogs).find(bsonArgument.capture());
        Document expected = new Document("$and", List.of(
                new Document("occurredAt", new Document("$gte", Date.from(OCCURRED_AT))),
                new Document("occurredAt", new Document("$lt", Date.from(end)))));
        assertEquals(expected.toBsonDocument(), bsonArgument.getValue().toBsonDocument());
    }

    @Test
    void searchesWithoutFiltersAndSortsNewestFirst() {
        when(activityLogs.find(any(Bson.class))).thenReturn(foundDocuments);
        stubFindResults(foundDocuments, mappedLogs, List.of());

        List<ActivityLog> logs = dao.searchLogs(new LogSearch(null, null, null, null, null, null));

        verify(activityLogs).find(bsonArgument.capture());
        assertTrue(bsonArgument.getValue().toBsonDocument().isEmpty());
        verify(foundDocuments).sort(Sorts.descending("occurredAt"));
        assertTrue(logs.isEmpty());
    }

    @Test
    void mapsLogFieldsAndHandlesMissingAccountOrCustomerId() {
        Instant viewedAt = OCCURRED_AT.plusSeconds(60);
        Document viewedAccounts = new Document("employeeId", 8L)
                .append("actionType", "VIEWING_CUSTOMER_ACCOUNTS")
                .append("customerId", 22L)
                .append("occurredAt", Date.from(viewedAt))
                .append("details", "Viewed accounts");
        Document frozeAccount = new Document("employeeId", 7L)
                .append("actionType", "FREEZING")
                .append("accountId", 101L)
                .append("occurredAt", Date.from(OCCURRED_AT))
                .append("details", "Froze account");
        when(activityLogs.find(any(Bson.class))).thenReturn(foundDocuments);
        stubFindResults(foundDocuments, mappedLogs, List.of(viewedAccounts, frozeAccount));

        List<ActivityLog> logs = dao.searchLogs(new LogSearch(null, null, null, null, null, null));

        assertEquals(2, logs.size());
        ActivityLog customerLog = logs.getFirst();
        assertEquals(8L, customerLog.getEmployeeId());
        assertEquals(Action.VIEWING_CUSTOMER_ACCOUNTS, customerLog.getActionType());
        assertNull(customerLog.getAccountId());
        assertEquals(22L, customerLog.getCustomerId());
        assertEquals(viewedAt, customerLog.getOccurredAt());
        assertEquals("Viewed accounts", customerLog.getDetails());

        ActivityLog accountLog = logs.getLast();
        assertEquals(101L, accountLog.getAccountId());
        assertNull(accountLog.getCustomerId());
    }

    @Test
    void wrapsSearchFailureAsDataAccessException() {
        MongoException failure = new MongoException("Log search failed");
        when(activityLogs.find(any(Bson.class))).thenThrow(failure);
        LogSearch search = new LogSearch(7L, null, null, null, null, null);

        DataAccessException exception = assertThrowsExactly(DataAccessException.class, () -> dao.searchLogs(search));

        assertEquals("Failed to search activity logs", exception.getMessage());
        assertSame(failure, exception.getCause());
    }

    @Test
    void createsAccountHistoryIndex() {
        dao.ensureIndexes();

        verify(activityLogs).createIndex(bsonArgument.capture());
        BsonDocument expected = new Document("accountId", 1).append("occurredAt", -1).toBsonDocument();
        assertIterableEquals(expected.entrySet(), bsonArgument.getValue().toBsonDocument().entrySet());
    }

    private void stubLogInsert(ObjectId logId) {
        when(activityLogs.insertOne(any(Document.class))).thenAnswer(invocation -> {
            // The driver adds the generated ID to the document passed to insertOne.
            Document document = invocation.getArgument(0);
            document.put("_id", logId);
            return InsertOneResult.acknowledged(new BsonObjectId(logId));
        });
    }
}
