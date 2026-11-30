package com.revature.banking.presentation;

import com.revature.banking.exception.BankException;
import com.revature.banking.model.Account;
import com.revature.banking.model.Customer;
import com.revature.banking.model.Transaction;
import com.revature.banking.service.EmployeeService;
import com.revature.banking.service.Session;

import java.math.BigDecimal;
import java.util.List;

public class EmployeeMenu {

    private final ConsoleIO io;
    private final EmployeeService employeeService;
    private final Session session;
    private final AccountNoteAction noteAction;
    private final ActivityLogAction activityLogAction;

    public EmployeeMenu(ConsoleIO io, EmployeeService employeeService, Session session) {
        this.io = io;
        this.employeeService = employeeService;
        this.session = session;
        this.noteAction = new AccountNoteAction(employeeService);
        this.activityLogAction = new ActivityLogAction(employeeService);
    }

    public void run() {
        String[] options = {
                "Search customers", "View a customer's accounts", "View an account's transactions",
                "Wire transfer", "Freeze an account", "Unfreeze an account", "List frozen accounts",
                "Create an account note or flag", "List accounts with open flags", "View and filter account notes",
                "View and filter activity logs", "Log out" };
        io.success("Logged in as employee " + session.getDisplayName() + ".");

        while (true) {
            int choice = io.menu("Employee menu", options);
            if (choice == options.length) {
                io.success("You have been logged out.");
                return;
            }
            try {
                switch (choice) {
                    case 1 -> searchCustomers();
                    case 2 -> customerAccounts();
                    case 3 -> accountHistory();
                    case 4 -> wireTransfer();
                    case 5 -> freeze();
                    case 6 -> unfreeze();
                    case 7 -> io.printAccounts(employeeService.getFrozenAccounts(session));
                    case 8 -> addAccountNote();
                    case 9 -> noteAction.listOpenFlags(io, session);
                    case 10 -> noteAction.viewAccountNotes(io, session);
                    case 11 -> activityLogAction.viewActivityLogs(io, session);
                }
            } catch (BankException e) {
                io.error(e.getMessage());
            }
        }
    }

    // US-20
    private void searchCustomers() {
        String text = io.readRequired("Name, username or email (partial is fine): ");
        for (Customer c : employeeService.searchCustomers(session, text)) {
            System.out.printf("  #%-5d %-15s %-25s %s%n", c.getCustomerId(), c.getUsername(),
                    c.getFullName(), c.getEmail());
        }
    }

    private void customerAccounts() {
        int customerId = io.readInt("Customer ID: ");
        Customer c = employeeService.getCustomer(session, customerId);
        System.out.println("  " + c.getFullName() + " (" + c.getUsername() + "), " + c.getEmail());
        io.printAccounts(employeeService.getCustomerAccounts(session, customerId));
    }

    private void accountHistory() {
        int accountId = io.readInt("Account #: ");
        Account a = employeeService.getAccount(session, accountId);
        System.out.println("  Account #" + accountId + " - " + a.getAccountType() + ", " + a.getStatus()
                + ", balance " + ConsoleIO.money(a.getBalance()));
        io.printTransactions(employeeService.getAccountHistory(session, accountId), true);
    }

    // US-22, US-23
    private void wireTransfer() {
        int fromId = io.readInt("From account #: ");
        int toId = io.readInt("To account #: ");
        BigDecimal amount = io.readAmount("Amount: $");

        String reason = io.readRequired("Reason / who requested it (required): ");
        if (!io.confirm("Wire " + ConsoleIO.money(amount) + " from #" + fromId + " to #" + toId + "?")) {
            System.out.println("  Wire transfer cancelled.");
            return;
        }

        var result = employeeService.wireTransfer(session, fromId, toId, amount, reason);
        Transaction t = result.transaction();
        io.success("Wire transfer complete (transaction #" + t.getTransactionId()
                + "). New balance of #" + fromId + ": " + ConsoleIO.money(t.getBalanceAfter()));
        printWarnings(result.warnings());
    }

    // US-24
    private void freeze() {
        int accountId = io.readInt("Account # to freeze: ");
        if (!io.confirm("Freeze account #" + accountId + "? Withdrawals and transfers out will be blocked")) {
            System.out.println("  Nothing was changed.");
            return;
        }
        List<String> warnings = employeeService.freezeAccount(session, accountId);
        io.success("Account #" + accountId + " is now FROZEN.");
        printWarnings(warnings);
    }

    // US-25
    private void unfreeze() {
        int accountId = io.readInt("Account # to unfreeze: ");
        String reason = io.readRequired("Outcome of the review (required): ");
        List<String> warnings = employeeService.unfreezeAccount(session, accountId, reason);
        io.success("Account #" + accountId + " is ACTIVE again.");
        printWarnings(warnings);
    }

    private void addAccountNote() {
        noteAction.addAccountNote(io, session);
    }

    private void printWarnings(List<String> warnings) {
        warnings.forEach(warning -> System.out.println("  [WARNING] " + warning));
    }
}
