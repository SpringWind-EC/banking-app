package com.revature.banking.service;

import com.revature.banking.dao.AccountDAO;
import com.revature.banking.dao.TransactionDAO;
import com.revature.banking.exception.AccessDeniedException;
import com.revature.banking.exception.AccountNotActiveException;
import com.revature.banking.exception.BankException;
import com.revature.banking.exception.InsufficientFundsException;
import com.revature.banking.exception.RecordNotFoundException;
import com.revature.banking.exception.ValidationException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.AccountType;
import com.revature.banking.model.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AccountServiceTest {

    @Mock
    private AccountDAO accountDAO;

    @Mock
    private TransactionDAO transactionDAO;

    private AccountService accountService;

    
    private final Session alice = new Session(Role.CUSTOMER, 1, "alice", "Alice Nguyen");

    @BeforeEach
    void setUp() {
        accountService = new AccountService(accountDAO, transactionDAO);
    }

    private Account account(int accountId, int customerId, String balance, AccountStatus status) {
        return new Account(accountId, customerId, AccountType.CHECKING, new BigDecimal(balance), status,
                LocalDateTime.now());
    }

    @Test
    @DisplayName("US-05/06: opening an account saves it")
    void testOpenAccount() {
        accountService.openAccount(alice, AccountType.SAVINGS);
        verify(accountDAO).insertAccount(any(Account.class));
    }

    @Test
    @DisplayName("US-07: customers see the accounts returned for their own customer id")
    void testGetMyAccounts() {
        List<Account> accounts = List.of(account(10, 1, "100.00", AccountStatus.ACTIVE));
        when(accountDAO.selectAccountsByCustomerId(1)).thenReturn(accounts);

        assertEquals(accounts, accountService.getMyAccounts(alice));
    }

    @Test
    @DisplayName("US-08: a customer cannot view someone else's account")
    void testCannotViewOtherCustomersAccount() {
        when(accountDAO.selectAccountById(30)).thenReturn(account(30, 2, "750.00", AccountStatus.ACTIVE));

        assertThrows(RecordNotFoundException.class, () -> accountService.getMyAccount(alice, 30));
    }

    @Test
    @DisplayName("US-09: an account with money in it cannot be closed")
    void testCloseAccountWithBalance() {
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "5.00", AccountStatus.ACTIVE));

        assertThrows(ValidationException.class, () -> accountService.closeAccount(alice, 10));
        verify(accountDAO, never()).updateAccountStatus(10, AccountStatus.CLOSED);
    }

    @Test
    @DisplayName("US-09: an empty active account is closed")
    void testCloseEmptyAccount() {
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "0.00", AccountStatus.ACTIVE));

        accountService.closeAccount(alice, 10);
        verify(accountDAO).updateAccountStatus(10, AccountStatus.CLOSED);
    }

    @Test
    @DisplayName("US-10: a valid deposit is passed to the DAO")
    void testDeposit() {
        BigDecimal amount = new BigDecimal("50.00");
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "100.00", AccountStatus.ACTIVE));
        when(transactionDAO.deposit(10, amount, "paycheck", null)).thenReturn(true);

        accountService.deposit(alice, 10, amount, " paycheck ");
        verify(transactionDAO).deposit(10, amount, "paycheck", null);
    }

    @Test
    @DisplayName("US-10: zero, negative and 3-decimal amounts are rejected")
    void testInvalidAmounts() {
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "100.00", AccountStatus.ACTIVE));

        assertThrows(ValidationException.class, () -> accountService.deposit(alice, 10, new BigDecimal("0"), null));
        assertThrows(ValidationException.class, () -> accountService.deposit(alice, 10, new BigDecimal("-5"), null));
        assertThrows(ValidationException.class, () -> accountService.deposit(alice, 10, new BigDecimal("1.005"), null));
        verify(transactionDAO, never()).deposit(anyInt(), any(BigDecimal.class), any(), any());
    }

    @Test
    @DisplayName("US-10: a closed account cannot receive deposits")
    void testDepositIntoClosedAccount() {
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "0.00", AccountStatus.CLOSED));

        assertThrows(AccountNotActiveException.class, () ->
                accountService.deposit(alice, 10, new BigDecimal("5.00"), null));
    }

    @Test
    @DisplayName("US-12: a withdrawal larger than the balance is blocked")
    void testOverdraftPrevented() {
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "20.00", AccountStatus.ACTIVE));

        assertThrows(InsufficientFundsException.class, () ->
                accountService.withdraw(alice, 10, new BigDecimal("20.01"), null));
        verify(transactionDAO, never()).withdraw(anyInt(), any(BigDecimal.class), any(), any());
    }

    @Test
    @DisplayName("US-26: withdrawing from a frozen account shows a clear message")
    void testFrozenAccountMessage() {
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "100.00", AccountStatus.FROZEN));

        AccountNotActiveException e = assertThrows(AccountNotActiveException.class, () ->
                accountService.withdraw(alice, 10, new BigDecimal("10.00"), null));
        assertEquals("Account 10 is frozen. Please contact the bank.", e.getMessage());
    }

    @Test
    @DisplayName("US-13/14: a valid transfer is passed to the DAO")
    void testTransfer() {
        BigDecimal amount = new BigDecimal("25.00");
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "100.00", AccountStatus.ACTIVE));
        // doReturn() is used for the second account because the same method is stubbed twice
        doReturn(account(30, 2, "750.00", AccountStatus.ACTIVE)).when(accountDAO).selectAccountById(30);
        when(transactionDAO.transfer(10, 30, amount, "rent")).thenReturn(true);

        accountService.transfer(alice, 10, 30, amount, "rent");
        verify(transactionDAO).transfer(10, 30, amount, "rent");
    }

    @Test
    @DisplayName("US-14: a transfer to an account that does not exist is rejected")
    void testTransferToMissingAccount() {
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "100.00", AccountStatus.ACTIVE));

        assertThrows(RecordNotFoundException.class, () ->
                accountService.transfer(alice, 10, 999, new BigDecimal("1.00"), null));
        verify(transactionDAO, never()).transfer(anyInt(), anyInt(), any(BigDecimal.class), anyString());
    }

    @Test
    @DisplayName("US-13: transferring to the same account is rejected")
    void testTransferToSameAccount() {
        assertThrows(ValidationException.class, () ->
                accountService.transfer(alice, 10, 10, new BigDecimal("1.00"), null));
    }

    @Test
    @DisplayName("US-15: if the DAO could not complete the transfer, the user is told")
    void testTransferFailsInDAO() {
        BigDecimal amount = new BigDecimal("25.00");
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "100.00", AccountStatus.ACTIVE));
        // doReturn() is used for the second account because the same method is stubbed twice
        doReturn(account(30, 2, "750.00", AccountStatus.ACTIVE)).when(accountDAO).selectAccountById(30);
        when(transactionDAO.transfer(10, 30, amount, null)).thenReturn(false);

        BankException e = assertThrows(BankException.class, () ->
                accountService.transfer(alice, 10, 30, amount, null));
        assertTrue(e.getMessage().contains("No money was moved"));
    }

    @Test
    @DisplayName("US-16: history comes from the DAO for the customer's own account")
    void testHistory() {
        List<Transaction> history = List.of(new Transaction());
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "100.00", AccountStatus.ACTIVE));
        when(transactionDAO.selectTransactionsByAccountId(10)).thenReturn(history);

        assertEquals(history, accountService.getHistory(alice, 10));
    }

    @Test
    @DisplayName("US-17: a date range that ends before it starts is rejected")
    void testHistoryBadDateRange() {
        when(accountDAO.selectAccountById(10)).thenReturn(account(10, 1, "100.00", AccountStatus.ACTIVE));

        assertThrows(ValidationException.class, () -> accountService.getHistoryBetween(alice, 10,
                LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 1)));
    }

    @Test
    @DisplayName("US-21: an employee session cannot use customer account features")
    void testEmployeeBlockedFromCustomerFeatures() {
        Session employee = new Session(Role.EMPLOYEE, 5, "jsmith", "Jordan Smith");

        assertThrows(AccessDeniedException.class, () -> accountService.getMyAccounts(employee));
        assertThrows(AccessDeniedException.class, () -> accountService.openAccount(employee, AccountType.CHECKING));
        verify(accountDAO, never()).insertAccount(any(Account.class));
    }
}
