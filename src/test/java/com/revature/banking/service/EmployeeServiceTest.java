package com.revature.banking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import org.junit.jupiter.api.Test;

import com.revature.banking.dao.AccountDAO;
import com.revature.banking.dao.AccountNoteDAO;
import com.revature.banking.dao.ActivityLogDAO;
import com.revature.banking.dao.TransactionDAO;
import com.revature.banking.exception.AccessDeniedException;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.exception.NoteAuditException;
import com.revature.banking.exception.RecordNotFoundException;
import com.revature.banking.exception.ValidationException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.LogSearch;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.NoteSearch.TagMatch;
import com.revature.banking.model.Transaction;

public class EmployeeServiceTest {
    private final Session employee = new Session(Role.EMPLOYEE, 7, "employee", "Employee");
    private final Session customer = new Session(Role.CUSTOMER, 11, "customer", "Customer");
    private final List<AccountNote> notes = new ArrayList<>();
    private final List<Long> transactionLookups = new ArrayList<>();
    private final List<Integer> accountLookups = new ArrayList<>();
    private final List<String> writes = new ArrayList<>();

    private Map<Integer, Account> accounts = Map.of(25, new Account());
    private List<Long> openFlagIds = List.of();
    private int openFlagQueries;
    private Transaction transaction;
    private NoteSearch queriedNotes;
    private LogSearch queriedLogs;
    private DataAccessException noteFailure;
    private DataAccessException logFailure;

    private final EmployeeService service = new EmployeeService(
            null,
            fake(AccountDAO.class, (method, args) -> switch (method) {
                case "selectAccountById" -> {
                    int id = (Integer) args[0];
                    accountLookups.add(id);
                    yield accounts.get(id);
                }
                case "updateAccountStatusIfCurrent" -> {
                    Account account = accounts.get(args[0]);
                    assertEquals(args[1], account.getStatus());
                    account.setStatus((AccountStatus) args[2]);
                    writes.add("status committed");
                    yield true;
                }
                default -> throw new AssertionError(method);
            }),
            fake(TransactionDAO.class, (method, args) -> switch (method) {
                case "selectTransactionById" -> {
                    transactionLookups.add((Long) args[0]);
                    yield transaction;
                }
                case "wireTransfer" -> {
                    Account from = accounts.get(args[0]);
                    Account to = accounts.get(args[1]);
                    BigDecimal amount = (BigDecimal) args[2];
                    from.setBalance(from.getBalance().subtract(amount));
                    to.setBalance(to.getBalance().add(amount));
                    writes.add("wire committed");
                    yield transaction;
                }
                default -> throw new AssertionError(method);
            }),
            new AccountNoteService(fake(AccountNoteDAO.class, (method, args) -> switch (method) {
                case "createAccountNote" -> {
                    writes.add("create note");
                    if (noteFailure != null) {
                        throw noteFailure;
                    }
                    notes.add((AccountNote) args[0]);
                    yield "note-id";
                }
                case "findOpenFlag" -> {
                    openFlagQueries++;
                    yield openFlagIds;
                }
                case "searchNotes" -> {
                    queriedNotes = (NoteSearch) args[0];
                    yield List.of();
                }
                default -> throw new AssertionError(method);
            })),
            new ActivityLogService(fake(ActivityLogDAO.class, (method, args) -> switch (method) {
                case "searchLogs" -> {
                    queriedLogs = (LogSearch) args[0];
                    yield List.of();
                }
                case "createAcctivityLog" -> {
                    writes.add(((ActivityLog) args[0]).getActionType().name());
                    if (logFailure != null) {
                        throw logFailure;
                    }
                    yield "log-id";
                }
                default -> throw new AssertionError(method);
            })));

    @Test
    public void createsFlagWithMatchingTransactionAndSessionAuthor() {
        transaction = new Transaction();
        transaction.setAccountId(25);

        assertEquals("note-id", service.createAccountNote(employee, 25, "Review transfer", 31L,
                List.of("Suspicious Activity")));
        assertEquals(List.of(31L), transactionLookups);
        assertEquals(1, notes.size());
        AccountNote note = notes.getFirst();
        assertEquals(7L, note.getEmployeeId());
        assertEquals(25L, note.getAccountId());
        assertEquals(Long.valueOf(31), note.getRelatedTransactionId());
        assertTrue(note.isFlag());
    }

    @Test
    public void noteWithoutTransactionSkipsTransactionLookup() {
        service.createAccountNote(employee, 25, "Customer called", null, List.of("general"));
        assertTrue(transactionLookups.isEmpty());
        assertNull(notes.getFirst().getRelatedTransactionId());
    }

    @Test
    public void missingAccountOrCustomerSessionCannotCreateNote() {
        accounts = Map.of();
        expectFailure(RecordNotFoundException.class,
                () -> service.createAccountNote(employee, 25, "Note", 31L, List.of("general")));
        expectFailure(AccessDeniedException.class,
                () -> service.createAccountNote(customer, 25, "Note", 31L, List.of("general")));
        assertEquals(List.of(25), accountLookups);
        assertTrue(transactionLookups.isEmpty());
        assertTrue(notes.isEmpty());
    }

    @Test
    public void missingOrMismatchedTransactionCannotCreateNote() {
        expectFailure(ValidationException.class,
                () -> service.createAccountNote(employee, 25, "Note", 31L, List.of("general")));
        transaction = new Transaction();
        transaction.setAccountId(26);
        transaction.setCounterpartyAccountId(25);
        expectFailure(ValidationException.class,
                () -> service.createAccountNote(employee, 25, "Note", 31L, List.of("general")));
        assertTrue(notes.isEmpty());
    }

    @Test
    public void openFlagsLoadExistingAccountsInQueryOrder() {
        Account first = new Account();
        Account second = new Account();
        accounts = Map.of(25, second, 40, first);
        openFlagIds = List.of(40L, 38L, Long.MAX_VALUE, 25L);

        assertEquals(List.of(first, second), service.getOpenFlaggedAccounts(employee));
        assertEquals(List.of(40, 38, 25), accountLookups);
        assertEquals(1, openFlagQueries);
    }

    @Test
    public void customerCannotQueryOpenFlags() {
        expectFailure(AccessDeniedException.class, () -> service.getOpenFlaggedAccounts(customer));
        assertEquals(0, openFlagQueries);
        assertTrue(accountLookups.isEmpty());
    }

    @Test
    public void employeeCanQueryNotesAndActivityLogsWithFilters() {
        Instant start = Instant.parse("2026-11-27T00:00:00Z");
        Instant end = start.plusSeconds(86400);
        NoteSearch noteFilter = new NoteSearch(25L, 7L, start, end, List.of("Suspicious Activity"), TagMatch.ANY);
        LogSearch logFilter = new LogSearch(7L, Action.CREATING_NOTES, start, end, 25L, null);

        service.searchAccountNotes(employee, noteFilter);
        service.searchActivityLogs(employee, logFilter);

        assertEquals(new NoteSearch(25L, 7L, start, end, List.of("suspicious-activity"), TagMatch.ANY), queriedNotes);
        assertEquals(logFilter, queriedLogs);
    }

    @Test
    public void customerCannotReadNotesOrActivityLogs() {
        NoteSearch noteFilter = new NoteSearch(null, null, null, null, List.of(), TagMatch.ANY);
        LogSearch logFilter = new LogSearch(null, null, null, null, null, null);

        expectFailure(AccessDeniedException.class, () -> service.searchAccountNotes(customer, noteFilter));
        expectFailure(AccessDeniedException.class, () -> service.searchActivityLogs(customer, logFilter));

        assertNull(queriedNotes);
        assertNull(queriedLogs);
    }

    @Test
    public void mongoFailuresDoNotUndoACommittedWire() {
        Account from = activeAccountWithBalance("50.00");
        Account to = activeAccountWithBalance("20.00");
        accounts = Map.of(25, from, 26, to);
        transaction = new Transaction();
        transaction.setTransactionId(81);
        noteFailure = new DataAccessException("MongoDB note unavailable", null);
        logFailure = new DataAccessException("MongoDB audit unavailable", null);

        var result = service.wireTransfer(employee, 25, 26, new BigDecimal("9.00"), "Requested by customer");

        assertSame(transaction, result.transaction());
        assertEquals(List.of("wire committed", "create note", "WIRE_TRANSFERS"), writes);
        assertEquals(new BigDecimal("41.00"), from.getBalance());
        assertEquals(new BigDecimal("29.00"), to.getBalance());
        assertEquals(2, result.warnings().size());
        assertTrue(result.warnings().getFirst().contains("Check the account notes"));
    }

    @Test
    public void unfreezeReportsTheSavedNoteWhenItsAuditFails() {
        Account account = accounts.get(25);
        account.setStatus(AccountStatus.FROZEN);
        noteFailure = new NoteAuditException("saved-note-id", new DataAccessException("Audit unavailable", null));

        List<String> warnings = service.unfreezeAccount(employee, 25, "Review complete");

        assertEquals(AccountStatus.ACTIVE, account.getStatus());
        assertEquals(List.of("status committed", "create note", "UNFREEZING"), writes);
        assertEquals(List.of(noteFailure.getMessage()), warnings);
    }

    @Test
    public void mongoAuditFailureLeavesTheAccountFrozen() {
        Account account = accounts.get(25);
        account.setStatus(AccountStatus.ACTIVE);
        logFailure = new DataAccessException("Audit unavailable", null);

        List<String> warnings = service.freezeAccount(employee, 25);

        assertEquals(AccountStatus.FROZEN, account.getStatus());
        assertEquals(List.of("status committed", "FREEZING"), writes);
        assertEquals(1, warnings.size());
    }

    private static Account activeAccountWithBalance(String balance) {
        Account account = new Account();
        account.setStatus(AccountStatus.ACTIVE);
        account.setBalance(new BigDecimal(balance));
        return account;
    }

    private static void expectFailure(Class<? extends RuntimeException> expected, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            if (expected.isInstance(e)) {
                return;
            }
            throw e;
        }
        throw new AssertionError("Expected " + expected.getSimpleName());
    }

    private static <T> T fake(Class<T> type, BiFunction<String, Object[], Object> invoke) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, args) -> invoke.apply(method.getName(), args)));
    }
}
