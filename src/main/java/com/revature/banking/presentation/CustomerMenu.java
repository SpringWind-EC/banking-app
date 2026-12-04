package com.revature.banking.presentation;

import com.revature.banking.exception.BankException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.AccountType;
import com.revature.banking.model.Customer;
import com.revature.banking.model.Transaction;
import com.revature.banking.model.TransactionType;
import com.revature.banking.service.AccountService;
import com.revature.banking.service.AuthService;
import com.revature.banking.service.Session;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;


public class CustomerMenu {

    private final ConsoleIO io;
    private final AuthService authService;
    private final AccountService accountService;
    private final Session session;
    private final CustomerAccountPicker accountPicker;

    public CustomerMenu(ConsoleIO io, AuthService authService, AccountService accountService, Session session) {
        this.io = io;
        this.authService = authService;
        this.accountService = accountService;
        this.session = session;
        this.accountPicker = new CustomerAccountPicker(accountService);
    }

    public void run() {
        String[] options = {
                "View my accounts", "Open a new account", "Deposit", "Withdraw", "Transfer money",
                "Transaction history", "Close an account", "View / update my profile", "Change password",
                "Log out"};
        io.success("Welcome, " + session.getDisplayName() + "!");

        while (true) {
            int choice = io.menu("Customer menu", options);
            if (choice == 10) {
                io.success("You have been logged out.");
                return;
            }
            try {
                switch (choice) {
                    case 1 -> viewAccounts();
                    case 2 -> openAccount();
                    case 3 -> deposit();
                    case 4 -> withdraw();
                    case 5 -> transfer();
                    case 6 -> history();
                    case 7 -> closeAccount();
                    case 8 -> profile();
                    case 9 -> changePassword();
                }
            } catch (BankException e) {
                io.error(e.getMessage());
            }
        }
    }

    private void viewAccounts() {
        List<Account> accounts = accountService.getMyAccounts(session);
        io.printAccounts(accounts);
        for (Account a : accounts) {
            if (a.getStatus() == AccountStatus.FROZEN) {
                System.out.println("  Account #" + a.getAccountId() + " is frozen. Please contact the bank.");
            }
        }
    }

    private void openAccount() {
        int type = io.menu("Open an account", new String[]{"Checking", "Savings", "Cancel"});
        if (type == 3) {
            return;
        }
        accountService.openAccount(session, type == 1 ? AccountType.CHECKING : AccountType.SAVINGS);
        io.success("Your new account is open:");
        io.printAccounts(accountService.getMyAccounts(session));
    }

    private void deposit() {
        Account account = accountPicker.chooseMyAccount(io, session, "Deposit into which account?");
        if (account == null) {
            return;
        }
        int accountId = account.getAccountId();
        BigDecimal amount = io.readAmount("Amount: $");
        String memo = io.readLine("Memo (optional): ");
        accountService.deposit(session, accountId, amount, memo);
        io.success("Deposited " + ConsoleIO.money(amount) + ". New balance: "
                + ConsoleIO.money(accountService.getMyAccount(session, accountId).getBalance()));
    }

    private void withdraw() {
        Account account = accountPicker.chooseMyAccount(io, session, "Withdraw from which account?");
        if (account == null) {
            return;
        }
        int accountId = account.getAccountId();
        BigDecimal amount = io.readAmount("Amount: $");
        String memo = io.readLine("Memo (optional): ");
        accountService.withdraw(session, accountId, amount, memo);
        io.success("Withdrew " + ConsoleIO.money(amount) + ". New balance: "
                + ConsoleIO.money(accountService.getMyAccount(session, accountId).getBalance()));
    }

    private void transfer() {
        Account from = accountPicker.chooseMyAccount(io, session, "Transfer from which account?");
        if (from == null) {
            return;
        }
        int fromId = from.getAccountId();
        Integer toId = accountPicker.chooseTransferDestination(io, session, fromId);
        if (toId == null) {
            return;
        }
        BigDecimal amount = io.readAmount("Amount: $");
        String memo = io.readLine("Memo (optional): ");
        if (!io.confirm("Transfer " + ConsoleIO.money(amount) + " from #" + fromId + " to #" + toId + "?")) {
            System.out.println("  Transfer cancelled.");
            return;
        }
        accountService.transfer(session, fromId, toId, amount, memo);
        io.success("Transferred " + ConsoleIO.money(amount) + ". Balance of #" + fromId + ": "
                + ConsoleIO.money(accountService.getMyAccount(session, fromId).getBalance()));
    }

    // US-16, US-17
    private void history() {
        Account account = accountPicker.chooseMyAccount(io, session, "Show history for which account?");
        if (account == null) {
            return;
        }
        int accountId = account.getAccountId();
        int filter = io.menu("Filter", new String[]{"Show all", "By type", "By date range"});
        List<Transaction> transactions;
        if (filter == 2) {
            TransactionType[] types = TransactionType.values();
            String[] names = new String[types.length];
            for (int i = 0; i < types.length; i++) {
                names[i] = types[i].name();
            }
            TransactionType type = types[io.menu("Transaction type", names) - 1];
            transactions = accountService.getHistoryByType(session, accountId, type);
        } else if (filter == 3) {
            LocalDate from = io.readDate("From date (MM/dd/yyyy): ");
            LocalDate to = io.readDate("To date (MM/dd/yyyy): ");
            transactions = accountService.getHistoryBetween(session, accountId, from, to);
        } else {
            transactions = accountService.getHistory(session, accountId);
        }
        System.out.println("Transactions for account #" + accountId + " (newest first):");
        io.printTransactions(transactions, false);
    }

    private void closeAccount() {
        Account account = accountPicker.chooseMyAccount(io, session, "Close which account?");
        if (account == null) {
            return;
        }
        int accountId = account.getAccountId();
        if (!io.confirm("Close account #" + accountId + "? This cannot be undone")) {
            System.out.println("  Nothing was changed.");
            return;
        }
        accountService.closeAccount(session, accountId);
        io.success("Account #" + accountId + " is now closed.");
    }

    // US-03
    private void profile() {
        Customer c = authService.getProfile(session);
        System.out.println("  Name:    " + c.getFullName());
        System.out.println("  Email:   " + c.getEmail());
        System.out.println("  Phone:   " + (c.getPhone() == null ? "-" : c.getPhone()));
        System.out.println("  Address: " + (c.getAddress() == null ? "-" : c.getAddress()));
        if (!io.confirm("Update your profile?")) {
            return;
        }
        System.out.println("  Press Enter to keep the current value.");
        String first = blankToNull(io.readLine("First name: "));
        String last = blankToNull(io.readLine("Last name: "));
        String email = blankToNull(io.readLine("Email: "));
        String phone = blankToNull(io.readLine("Phone: "));
        String address = blankToNull(io.readLine("Address: "));
        authService.updateProfile(session, first, last, email, phone, address);
        io.success("Profile updated.");
    }

    // US-04
    private void changePassword() {
        String current = io.readPassword("Current password: ");
        String newPassword = io.readPassword("New password: ");
        String repeat = io.readPassword("Repeat new password: ");
        if (!newPassword.equals(repeat)) {
            io.error("The new passwords don't match. Nothing was changed.");
            return;
        }
        authService.changePassword(session, current, newPassword);
        io.success("Password changed.");
    }

    private String blankToNull(String value) {
        return value.isEmpty() ? null : value;
    }
}
