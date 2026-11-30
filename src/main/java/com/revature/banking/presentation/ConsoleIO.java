package com.revature.banking.presentation;

import com.revature.banking.exception.ValidationException;
import com.revature.banking.model.Account;
import com.revature.banking.model.Transaction;
import com.revature.banking.service.InputValidator;

import java.io.Console;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;

public class ConsoleIO {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MM/dd/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm");

    private final Scanner scanner;

    public ConsoleIO(Scanner scanner) {
        this.scanner = scanner;
    }

    

    public String readLine(String prompt) {
        return readRawLine(prompt).trim();
    }

    String readRawLine(String prompt) {
        System.out.print(prompt);
        return scanner.nextLine();
    }

    public String readPassword(String prompt) {
        Console console = System.console();
        if (console == null) {
            return readRawLine(prompt);
        }
        char[] password = console.readPassword("%s", prompt);
        if (password == null) {
            throw new NoSuchElementException();
        }
        try {
            return new String(password);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    public String readRequired(String prompt) {
        String value = readLine(prompt);
        while (value.isEmpty()) {
            System.out.println("  This field is required.");
            value = readLine(prompt);
        }
        return value;
    }

    
    public int menu(String title, String[] options) {
        System.out.println();
        System.out.println("=== " + title + " ===");
        for (int i = 0; i < options.length; i++) {
            System.out.println("  " + (i + 1) + ". " + options[i]);
        }
        while (true) {
            int choice = readInt("Choose an option: ");
            if (choice >= 1 && choice <= options.length) {
                return choice;
            }
            System.out.println("  Enter a number from 1 to " + options.length + ".");
        }
    }

    public int readInt(String prompt) {
        while (true) {
            String text = readLine(prompt);
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                System.out.println("  Please enter a whole number.");
            }
        }
    }

    public BigDecimal readAmount(String prompt) {
        while (true) {
            try {
                return InputValidator.parseAmount(readLine(prompt));
            } catch (ValidationException e) {
                System.out.println("  " + e.getMessage());
            }
        }
    }

    public LocalDate readDate(String prompt) {
        while (true) {
            String text = readLine(prompt);
            try {
                return LocalDate.parse(text, DATE_FORMAT);
            } catch (DateTimeParseException e) {
                System.out.println("  Enter the date as MM/dd/yyyy, e.g. 11/01/2026.");
            }
        }
    }

    public boolean confirm(String prompt) {
        while (true) {
            String answer = readLine(prompt + " (y/n): ").toLowerCase();
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no")) {
                return false;
            }
            System.out.println("  Please answer y or n.");
        }
    }

    

    public void success(String message) {
        System.out.println("  [OK] " + message);
    }

    public void error(String message) {
        System.out.println("  [ERROR] " + message);
    }

    public static String money(BigDecimal amount) {
        return String.format("$%,.2f", amount);
    }

    public void printAccounts(List<Account> accounts) {
        if (accounts.isEmpty()) {
            System.out.println("  No accounts found.");
            return;
        }
        System.out.printf("  %-8s %-10s %15s  %-8s%n", "Number", "Type", "Balance", "Status");
        for (Account a : accounts) {
            System.out.printf("  %-8s %-10s %15s  %-8s%n",
                    "#" + a.getAccountId(), a.getAccountType(), money(a.getBalance()), a.getStatus());
        }
    }

    // US-18: shows the date, type, amount and resulting balance of each transaction
    public void printTransactions(List<Transaction> transactions, boolean showEmployee) {
        if (transactions.isEmpty()) {
            System.out.println("  No transactions found.");
            return;
        }
        System.out.printf("  %-16s %-13s %13s %14s  %s%n", "Date", "Type", "Amount", "Balance after", "Details");
        for (Transaction t : transactions) {
            String sign = t.getTransactionType().isCredit() ? "+" : "-";
            String details = "";
            if (showEmployee && t.getInitiatedByEmployeeId() != null) {
                details += "[employee #" + t.getInitiatedByEmployeeId() + "] ";
            }
            if (t.getCounterpartyAccountId() != null) {
                details += (t.getTransactionType().isCredit() ? "from #" : "to #") + t.getCounterpartyAccountId() + " ";
            }
            if (t.getDescription() != null) {
                details += t.getDescription();
            }
            System.out.printf("  %-16s %-13s %13s %14s  %s%n",
                    t.getCreatedAt().format(DATE_TIME_FORMAT), t.getTransactionType(),
                    sign + money(t.getAmount()), money(t.getBalanceAfter()), details);
        }
    }
}

