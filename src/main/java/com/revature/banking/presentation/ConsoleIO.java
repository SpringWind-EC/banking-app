package com.revature.banking.presentation;

import com.revature.banking.exception.ValidationException;
import com.revature.banking.model.Account;
import com.revature.banking.model.Transaction;
import com.revature.banking.service.InputValidator;

import java.io.Console;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.function.Function;

public class ConsoleIO {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MM/dd/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm");
    private static final ZoneId DISPLAY_ZONE = ZoneId.systemDefault();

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

    <T> T chooseFilter(String title, String anyLabel, List<T> choices, Function<T, String> label) {
        List<String> options = new ArrayList<>();
        options.add(anyLabel);
        choices.stream().map(label).forEach(options::add);
        int choice = menu(title, options.toArray(String[]::new));
        return choice == 1 ? null : choices.get(choice - 2);
    }

    Long chooseEmployeeFilter(String title, List<Long> employeeIds) {
        return chooseFilter(title, "Any employee", employeeIds.stream().distinct().sorted().toList(),
                id -> "Employee #" + id);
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

    record DateRange(Instant fromInclusive, Instant toExclusive) {
    }

    DateRange chooseDateRange() {
        int choice = menu("Date range (" + DISPLAY_ZONE.getId() + ")",
                new String[] { "Any date", "On or after a date", "On or before a date", "Between two dates" });
        LocalDate from = choice == 2 || choice == 4 ? readDate("Start date (MM/dd/yyyy): ") : null;
        LocalDate to = choice == 3 || choice == 4 ? readDate("End date (MM/dd/yyyy): ") : null;
        while (from != null && to != null && to.isBefore(from)) {
            error("The end date must be on or after the start date.");
            to = readDate("End date (MM/dd/yyyy): ");
        }
        // The query uses an exclusive upper bound so the entire last day is included.
        return new DateRange(from == null ? null : from.atStartOfDay(DISPLAY_ZONE).toInstant(),
                to == null ? null : to.plusDays(1).atStartOfDay(DISPLAY_ZONE).toInstant());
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

    static String formatDateTime(LocalDateTime dateTime) {
        return dateTime.format(DATE_TIME_FORMAT);
    }

    static String formatTimestamp(Instant timestamp) {
        return formatDateTime(LocalDateTime.ofInstant(timestamp, DISPLAY_ZONE));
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
        System.out.printf("  %-14s %-16s %-13s %13s %14s  %s%n",
                "Transaction ID", "Date", "Type", "Amount", "Balance after", "Details");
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
            System.out.printf("  %-14s %-16s %-13s %13s %14s  %s%n",
                    t.getTransactionId(), formatDateTime(t.getCreatedAt()), t.getTransactionType(),
                    sign + money(t.getAmount()), money(t.getBalanceAfter()), details);
        }
    }
}

