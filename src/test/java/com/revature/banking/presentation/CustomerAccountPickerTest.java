package com.revature.banking.presentation;

import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.AccountType;
import com.revature.banking.service.AccountService;
import com.revature.banking.service.Session;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CustomerAccountPickerTest {

    @Mock
    private AccountService accountService;

    @Mock
    private Session session;

    private final Account checking = new Account(4, 3, AccountType.CHECKING, new BigDecimal("200.00"),
            AccountStatus.ACTIVE, LocalDateTime.now());
    private final Account savings = new Account(5, 3, AccountType.SAVINGS, new BigDecimal("50.00"),
            AccountStatus.ACTIVE, LocalDateTime.now());

    // The typed text is what the customer enters at the menu prompts
    private ConsoleIO input(String typed) {
        return new ConsoleIO(new Scanner(typed));
    }

    @Test
    @DisplayName("Choosing a number from the list returns that account")
    void testChooseAccount() {
        when(accountService.getMyAccounts(session)).thenReturn(List.of(checking, savings));
        CustomerAccountPicker picker = new CustomerAccountPicker(accountService);

        assertEquals(savings, picker.chooseMyAccount(input("2\n"), session, "Choose"));
    }

    @Test
    @DisplayName("Cancel returns null")
    void testCancel() {
        when(accountService.getMyAccounts(session)).thenReturn(List.of(checking, savings));
        CustomerAccountPicker picker = new CustomerAccountPicker(accountService);

        assertNull(picker.chooseMyAccount(input("3\n"), session, "Choose"));
    }

    @Test
    @DisplayName("A customer with no accounts gets null")
    void testNoAccounts() {
        when(accountService.getMyAccounts(session)).thenReturn(List.of());
        CustomerAccountPicker picker = new CustomerAccountPicker(accountService);

        assertNull(picker.chooseMyAccount(input(""), session, "Choose"));
    }

    @Test
    @DisplayName("Transfer destination lists the customer's other accounts, not the one sending")
    void testDestinationOwnAccount() {
        when(accountService.getMyAccounts(session)).thenReturn(List.of(checking, savings));
        CustomerAccountPicker picker = new CustomerAccountPicker(accountService);

        // option 1 is savings (#5), because checking (#4) is the account sending the money
        assertEquals(5, picker.chooseTransferDestination(input("1\n"), session, 4));
    }

    @Test
    @DisplayName("Transfer destination can be another customer's account typed by number")
    void testDestinationOtherCustomer() {
        when(accountService.getMyAccounts(session)).thenReturn(List.of(checking, savings));
        CustomerAccountPicker picker = new CustomerAccountPicker(accountService);

        // 1 = savings, 2 = another customer's account, 3 = cancel
        assertEquals(30, picker.chooseTransferDestination(input("2\n30\n"), session, 4));
        assertNull(picker.chooseTransferDestination(input("3\n"), session, 4));
    }
}
