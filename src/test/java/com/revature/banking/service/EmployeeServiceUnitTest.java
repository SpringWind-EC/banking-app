package com.revature.banking.service;

import com.revature.banking.dao.AccountDAO;
import com.revature.banking.dao.AccountNoteDAO;
import com.revature.banking.dao.ActivityLogDAO;
import com.revature.banking.dao.CustomerDAO;
import com.revature.banking.dao.TransactionDAO;
import com.revature.banking.exception.BankException;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.exception.NoteAuditException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.AccountType;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.Transaction;
import com.revature.banking.model.TransactionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceUnitTest {
    private static final int EMPLOYEE_ID = 5;
    private static final int SOURCE_ID = 10;
    private static final int DESTINATION_ID = 20;
    private static final BigDecimal AMOUNT = new BigDecimal("25.00");
    private static final String REASON = "Vendor payment requested by Alice Nguyen";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 9, 0);

    @Mock private CustomerDAO customers;
    @Mock private AccountDAO accounts;
    @Mock private TransactionDAO transactions;
    @Mock private AccountNoteDAO notes;
    @Mock private ActivityLogDAO activityLogs;

    private final Session employee = new Session(Role.EMPLOYEE, EMPLOYEE_ID, "jsmith", "Jordan Smith");
    private final Transaction outgoing = new Transaction(41, SOURCE_ID, TransactionType.WIRE_OUT, AMOUNT,
            new BigDecimal("75.00"), DESTINATION_ID, EMPLOYEE_ID, REASON, NOW);
    private EmployeeService service;

    @BeforeEach
    void setUp() {
        service = new EmployeeService(customers, accounts, transactions, new AccountNoteService(notes),
                new ActivityLogService(activityLogs));
        when(accounts.selectAccountById(SOURCE_ID)).thenReturn(new Account(SOURCE_ID, 1, AccountType.CHECKING,
                new BigDecimal("100.00"), AccountStatus.ACTIVE, NOW));
        when(accounts.selectAccountById(DESTINATION_ID)).thenReturn(new Account(DESTINATION_ID, 2, AccountType.CHECKING,
                BigDecimal.ZERO, AccountStatus.ACTIVE, NOW));
    }

    @Test
    void completedWireLogsTheInitiatingEmployeeOnBothAccounts() {
        when(transactions.wireTransfer(SOURCE_ID, DESTINATION_ID, AMOUNT, REASON, EMPLOYEE_ID)).thenReturn(outgoing);

        var result = service.wireTransfer(employee, SOURCE_ID, DESTINATION_ID, AMOUNT, REASON);

        assertSame(outgoing, result.transaction());
        assertTrue(result.warnings().isEmpty());
        ArgumentCaptor<ActivityLog> logs = ArgumentCaptor.forClass(ActivityLog.class);
        InOrder writes = inOrder(transactions, activityLogs);
        writes.verify(transactions).wireTransfer(SOURCE_ID, DESTINATION_ID, AMOUNT, REASON, EMPLOYEE_ID);
        writes.verify(activityLogs, times(2)).createAcctivityLog(logs.capture());
        ActivityLog sent = logs.getAllValues().getFirst();
        ActivityLog received = logs.getAllValues().getLast();
        assertEquals((long) SOURCE_ID, sent.getAccountId());
        assertEquals((long) DESTINATION_ID, received.getAccountId());
        assertEquals((long) EMPLOYEE_ID, sent.getEmployeeId());
        assertEquals(sent.getEmployeeId(), received.getEmployeeId());
        assertEquals(Action.WIRE_TRANSFERS, sent.getActionType());
        assertEquals(sent.getActionType(), received.getActionType());
        assertNotNull(sent.getOccurredAt());
        assertEquals(sent.getOccurredAt(), received.getOccurredAt());
        assertEquals("Wire #41 to account #20", sent.getDetails());
        assertEquals("Wire #41 from account #10", received.getDetails());
    }

    @ParameterizedTest
    @ValueSource(ints = {SOURCE_ID, DESTINATION_ID})
    void failureOnEitherAccountStillAttemptsBothLogsAndReportsTheAffectedAccount(int failedAccountId) {
        when(transactions.wireTransfer(SOURCE_ID, DESTINATION_ID, AMOUNT, REASON, EMPLOYEE_ID)).thenReturn(outgoing);
        when(activityLogs.createAcctivityLog(any(ActivityLog.class))).thenAnswer(call -> {
            ActivityLog log = call.getArgument(0);
            if (log.getAccountId() == failedAccountId) {
                throw new DataAccessException("Audit unavailable", null);
            }
            return "saved";
        });

        var result = service.wireTransfer(employee, SOURCE_ID, DESTINATION_ID, AMOUNT, REASON);

        ArgumentCaptor<ActivityLog> logs = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogs, times(2)).createAcctivityLog(logs.capture());
        assertEquals(List.of((long) SOURCE_ID, (long) DESTINATION_ID),
                logs.getAllValues().stream().map(ActivityLog::getAccountId).toList());
        assertSame(outgoing, result.transaction());
        assertEquals(List.of("Could not confirm the wire-transfer activity log for account #" + failedAccountId + "."),
                result.warnings());
    }

    @Test
    void completedWireIsReturnedWhenTheNoteAndBothActivityLogsFail() {
        when(transactions.wireTransfer(SOURCE_ID, DESTINATION_ID, AMOUNT, REASON, EMPLOYEE_ID)).thenReturn(outgoing);
        when(notes.createAccountNote(any(AccountNote.class)))
                .thenThrow(new DataAccessException("Note write unavailable", null));
        when(activityLogs.createAcctivityLog(any(ActivityLog.class)))
                .thenThrow(new DataAccessException("Audit write unavailable", null));

        var result = service.wireTransfer(employee, SOURCE_ID, DESTINATION_ID, AMOUNT, REASON);

        assertSame(outgoing, result.transaction());
        assertEquals(List.of(
                "Could not confirm the wire note and its note-creation audit. "
                        + "Check the account notes before re-entering the note.",
                "Could not confirm the wire-transfer activity log for account #" + SOURCE_ID + ".",
                "Could not confirm the wire-transfer activity log for account #" + DESTINATION_ID + "."),
                result.warnings());
        verifyWireWritesInOrder();
    }

    @Test
    void completedWireReportsTheSavedNoteIdWhenOnlyItsNoteAuditFails() {
        when(transactions.wireTransfer(SOURCE_ID, DESTINATION_ID, AMOUNT, REASON, EMPLOYEE_ID)).thenReturn(outgoing);
        when(notes.createAccountNote(any(AccountNote.class))).thenThrow(new NoteAuditException("wire-note-41",
                new DataAccessException("Note audit unavailable", null)));

        var result = service.wireTransfer(employee, SOURCE_ID, DESTINATION_ID, AMOUNT, REASON);

        assertSame(outgoing, result.transaction());
        assertEquals(List.of("Account note wire-note-41 was saved. Its activity log could not be confirmed."),
                result.warnings());
        verifyWireWritesInOrder();
    }

    @Test
    void unsuccessfulWireDoesNotCreateActivityLogs() {
        assertThrows(BankException.class, () -> service.wireTransfer(employee, SOURCE_ID, DESTINATION_ID, AMOUNT, REASON));

        verifyNoInteractions(activityLogs, notes);
    }

    private void verifyWireWritesInOrder() {
        InOrder writes = inOrder(transactions, notes, activityLogs);
        writes.verify(transactions).wireTransfer(SOURCE_ID, DESTINATION_ID, AMOUNT, REASON, EMPLOYEE_ID);
        writes.verify(notes).createAccountNote(any(AccountNote.class));
        writes.verify(activityLogs, times(2)).createAcctivityLog(any(ActivityLog.class));
        verifyNoMoreInteractions(transactions, notes, activityLogs);
    }
}
