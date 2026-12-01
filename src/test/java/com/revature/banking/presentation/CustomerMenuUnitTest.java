package com.revature.banking.presentation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.AccountType;
import com.revature.banking.service.AccountService;
import com.revature.banking.service.AuthService;
import com.revature.banking.service.Session;

@ExtendWith(MockitoExtension.class)
class CustomerMenuUnitTest {

    private static final BigDecimal AMOUNT = new BigDecimal("25.00");
    private static final String MEMO = "Payment";
    private static final LocalDateTime OPENED_AT = LocalDateTime.of(2026, 11, 1, 12, 0);

    @Mock
    private ConsoleIO io;

    @Mock
    private AuthService authService;

    @Mock
    private AccountService accountService;

    @Mock
    private Session session;

    private final Account checking = new Account(4, 3, AccountType.CHECKING, new BigDecimal("200.00"),
            AccountStatus.ACTIVE, OPENED_AT);
    private final Account savings = new Account(5, 3, AccountType.SAVINGS, new BigDecimal("50.00"),
            AccountStatus.ACTIVE, OPENED_AT);

    private CustomerMenu customerMenu;

    @BeforeEach
    void setUp() {
        when(session.getDisplayName()).thenReturn("Alice Nguyen");
        customerMenu = new CustomerMenu(io, authService, accountService, session);
    }

    @Test
    void depositsIntoTheAccountNumberEnteredByTheCustomer() {
        chooseActionThenLogOut(3);
        when(accountService.getMyAccounts(session)).thenReturn(List.of(checking, savings));
        when(io.readInt("Deposit into account #: ")).thenReturn(5);
        enterAmountAndMemo();
        when(accountService.getMyAccount(session, 5)).thenReturn(savings);

        customerMenu.run();

        verify(io).printAccounts(List.of(checking, savings));
        verify(accountService).deposit(session, 5, AMOUNT, MEMO);
    }

    @Test
    void displaysAnEmptyListWhenTheCustomerHasNoAccounts() {
        chooseActionThenLogOut(1);
        when(accountService.getMyAccounts(session)).thenReturn(List.of());

        customerMenu.run();

        verify(io).printAccounts(List.of());
    }

    @ParameterizedTest
    @ValueSource(ints = {5, 30})
    void transfersToTheEnteredDestinationAccount(int destinationId) {
        enterTransferDetails(destinationId);
        when(io.confirm(anyString())).thenReturn(true);
        when(accountService.getMyAccount(session, 4)).thenReturn(checking);

        customerMenu.run();

        verify(io).printAccounts(List.of(checking, savings));
        verify(accountService).transfer(session, 4, destinationId, AMOUNT, MEMO);
    }

    @Test
    void decliningTransferConfirmationLeavesAccountsUntouched() {
        enterTransferDetails(30);
        when(io.confirm(anyString())).thenReturn(false);

        customerMenu.run();

        verify(io).confirm(anyString());
        verify(accountService).getMyAccounts(session);
        verifyNoMoreInteractions(accountService);
    }

    private void enterTransferDetails(int destinationId) {
        chooseActionThenLogOut(5);
        when(accountService.getMyAccounts(session)).thenReturn(List.of(checking, savings));
        when(io.readInt("From your account #: ")).thenReturn(4);
        when(io.readInt("To account # (yours or another customer's): ")).thenReturn(destinationId);
        enterAmountAndMemo();
    }

    private void enterAmountAndMemo() {
        when(io.readAmount("Amount: $")).thenReturn(AMOUNT);
        when(io.readLine("Memo (optional): ")).thenReturn(MEMO);
    }

    private void chooseActionThenLogOut(int action) {
        when(io.menu(eq("Customer menu"), any(String[].class))).thenReturn(action, 10);
    }
}
