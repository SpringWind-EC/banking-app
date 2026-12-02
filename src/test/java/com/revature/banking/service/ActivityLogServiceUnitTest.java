package com.revature.banking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.revature.banking.dao.ActivityLogDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.LogSearch;

class ActivityLogServiceUnitTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-01-15T10:00:00Z");
    private static final String CREATED_LOG_ID = "64b7f0c2e4b0a1a2b3c4d5e7";

    private FakeDAO dao;
    private ActivityLogService service;

    @BeforeEach
    void setUp() {
        dao = new FakeDAO();
        service = new ActivityLogService(dao);
    }

    @Test
    void createsActivityLogAndReturnsDaoId() {
        ActivityLog log = new ActivityLog(7L, Action.FREEZING, 101L, null, OCCURRED_AT, "Froze account");

        String id = service.createActivityLog(log);

        assertEquals(CREATED_LOG_ID, id);
        assertSame(log, dao.createdLog);
        assertEquals(1, dao.createCalls);
    }

    @Test
    void forwardsSearchCriteriaAndReturnsDaoResults() {
        LogSearch search = new LogSearch(
                7L, Action.UNFREEZING, OCCURRED_AT.minusSeconds(60), OCCURRED_AT.plusSeconds(60), 101L, null);
        ActivityLog log = new ActivityLog(7L, Action.UNFREEZING, 101L, null, OCCURRED_AT, "Unfroze account");
        List<ActivityLog> expected = List.of(log);
        dao.searchResults = expected;

        List<ActivityLog> results = service.searchLogs(search);

        assertSame(search, dao.receivedSearch);
        assertEquals(expected, results);
    }

    @Test
    void returnsEmptyListWhenNoLogsMatch() {
        LogSearch search = new LogSearch(
                7L, Action.FREEZING, OCCURRED_AT.minusSeconds(60), OCCURRED_AT.plusSeconds(60), 101L, null);
        dao.searchResults = List.of();

        List<ActivityLog> results = service.searchLogs(search);

        assertSame(search, dao.receivedSearch);
        assertEquals(List.of(), results);
    }

    @Test
    void propagatesDaoCreateFailure() {
        ActivityLog log = new ActivityLog(7L, Action.FREEZING, 101L, null, OCCURRED_AT, "Froze account");
        DataAccessException failure = new DataAccessException(
                "Failed to create activity log", new RuntimeException("Insert failed"));
        dao.createFailure = failure;

        DataAccessException actual = assertThrows(DataAccessException.class, () -> service.createActivityLog(log));

        assertSame(failure, actual);
        assertEquals(1, dao.createCalls);
    }

    @Test
    void propagatesDaoSearchFailure() {
        LogSearch search = new LogSearch(
                7L, Action.FREEZING, OCCURRED_AT.minusSeconds(60), OCCURRED_AT.plusSeconds(60), 101L, null);
        DataAccessException failure = new DataAccessException(
                "Failed to search activity logs", new RuntimeException("Search failed"));
        dao.searchFailure = failure;

        DataAccessException actual = assertThrows(DataAccessException.class, () -> service.searchLogs(search));

        assertSame(failure, actual);
        assertEquals(search, dao.receivedSearch);
    }

    private static final class FakeDAO implements ActivityLogDAO {
        private ActivityLog createdLog;
        private int createCalls;
        private DataAccessException createFailure;
        private LogSearch receivedSearch;
        private List<ActivityLog> searchResults = List.of();
        private DataAccessException searchFailure;

        @Override
        public String createAcctivityLog(ActivityLog activityLog) {
            createdLog = activityLog;
            createCalls++;
            if (createFailure != null) {
                throw createFailure;
            }
            return CREATED_LOG_ID;
        }

        @Override
        public List<ActivityLog> searchLogs(LogSearch search) {
            receivedSearch = search;
            if (searchFailure != null) {
                throw searchFailure;
            }
            return searchResults;
        }
    }
}
