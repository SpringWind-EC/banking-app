package com.revature.banking.presentation;

import com.revature.banking.exception.BankException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;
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
                    case 8 -> noteAction.addAccountNote(io, session);
                    case 9 -> noteAction.listOpenFlags(io, session);
                    case 10 -> noteAction.viewAccountNotes(io, session);
                    case 11 -> activityLogAction.viewActivityLogs(io, session);
                    case 12 -> io.success("You have been logged out.");
                }
            } catch (BankException e) {
                io.error(e.getMessage());
            }
        }
    }

    // US-20
    private void searchCustomers() {
        Customer customer = employeeService.getFirstCustomer(session);

        System.out.println("Example customer. FullName: " + customer.getFullName() + ", Username: ("
                + customer.getUsername() + "), Email:  "
                + customer.getEmail());

        String text = io.readRequired("Name, username or email (partial is fine): ");

        List<Customer> matches = employeeService.searchCustomers(session, text);
        if (matches.isEmpty()) {
            System.out.println("  No customers matched that search.");
        }
        for (Customer c : matches) {
            System.out.printf("  #%-5d %-15s %-25s %s%n", c.getCustomerId(), c.getUsername(),
                    c.getFullName(), c.getEmail());
        }
    }

    private void customerAccounts() {
        List<Customer> examples = employeeService.listCustomerExamples(session, 5);
        if (examples.isEmpty()) {
            System.out.println("  No customers found.");
            return;
        }

        System.out.println("  Example customers");
        for (Customer customer : examples) {
            System.out.printf("  Customer ID %-7d %s (%s)%n", customer.getCustomerId(), customer.getFullName(),
                    customer.getUsername());
        }

        int customerId = io.readInt("Customer ID: ");
        Customer c = employeeService.getCustomer(session, customerId);
        System.out.println("  " + c.getFullName() + " (" + c.getUsername() + "), " + c.getEmail());
        io.printAccounts(employeeService.getCustomerAccounts(session, customerId));
    }

    private void accountHistory() {
        if (!printAccountExamples("Example accounts", employeeService.listAccountsForSelection(session))) {
            return;
        }

        int accountId = io.readInt("Account #: ");
        Account a = employeeService.getAccount(session, accountId);
        System.out.println("  Account #" + accountId + " - " + a.getAccountType() + ", " + a.getStatus()
                + ", balance " + ConsoleIO.money(a.getBalance()));
        io.printTransactions(employeeService.getAccountHistory(session, accountId), true);
    }

    // US-22, US-23
    private void wireTransfer() {
        List<Account> accounts = employeeService.listAccountsForSelection(session);
        List<Account> sources = accounts.stream()
                .filter(a -> a.getStatus() == AccountStatus.ACTIVE && a.getBalance().signum() > 0)
                .toList();
        if (!printAccountExamples("Example source accounts", sources)) {
            return;
        }

        int fromId = io.readInt("From account #: ");
        List<Account> destinations = accounts.stream()
                .filter(a -> a.getAccountId() != fromId && a.getStatus() != AccountStatus.CLOSED)
                .toList();
        if (!printAccountExamples("Example destination accounts", destinations)) {
            return;
        }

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
        List<Account> activeAccounts = employeeService.listAccountsForSelection(session).stream()
                .filter(a -> a.getStatus() == AccountStatus.ACTIVE)
                .toList();
        if (!printAccountExamples("Example active accounts", activeAccounts)) {
            return;
        }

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
        if (!printAccountExamples("Example frozen accounts", employeeService.getFrozenAccounts(session))) {
            return;
        }

        int accountId = io.readInt("Account # to unfreeze: ");
        String reason = io.readRequired("Outcome of the review (required): ");
        List<String> warnings = employeeService.unfreezeAccount(session, accountId, reason);
        io.success("Account #" + accountId + " is ACTIVE again.");
        printWarnings(warnings);
    }

    private boolean printAccountExamples(String heading, List<Account> accounts) {
        System.out.println("  " + heading);
        if (accounts.isEmpty()) {
            System.out.println("  No eligible accounts found.");
            return false;
        }

        for (int i = 0; i < Math.min(5, accounts.size()); i++) {
            Account account = accounts.get(i);
            System.out.printf("  Account ID %-7d %s (%s)%n", account.getAccountId(), account.getAccountType(),
                    ConsoleIO.money(account.getBalance()));
        }
        return true;
    }

    private void printWarnings(List<String> warnings) {
        warnings.forEach(warning -> System.out.println("  [WARNING] " + warning));
    }
}
