package com.revature.banking.presentation;

import com.revature.banking.exception.BankException;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.exception.NoteAuditException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.NoteSearch.TagMatch;
import com.revature.banking.model.Transaction;
import com.revature.banking.service.EmployeeService;
import com.revature.banking.service.Session;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

public class AccountNoteAction {
    private final EmployeeService employeeService;
    private final AccountPicker accountPicker;

    public AccountNoteAction(EmployeeService employeeService) {
        this.employeeService = employeeService;
        this.accountPicker = new AccountPicker(employeeService);
    }

    public void addAccountNote(ConsoleIO io, Session session) {
        try {
            int kind = io.menu("Create an account note or flag",
                    new String[] { "Account note", "Suspicious-activity flag", "Cancel" });
            if (kind == 3) {
                return;
            }

            System.out.printf("  Author: %s (employee #%d)%n", session.getDisplayName(), session.getUserId());
            Account account = accountPicker.chooseAccount(io, session);
            if (account == null) {
                return;
            }
            int accountId = account.getAccountId();
            Long transactionId = chooseTransaction(io, session, accountId);
            String noteText = io.readRequired("Note text: ");

            boolean flag = kind == 2;
            List<String> tags = chooseTags(io, session, flag);
            if (tags.isEmpty()) {
                return;
            }

            String noteId = employeeService.createAccountNote(session, accountId, noteText, transactionId, tags);
            io.success((flag ? "Saved suspicious-activity flag " : "Saved note ") + noteId + ".");
        } catch (NoteAuditException e) {
            io.success("Saved note " + e.getNoteId() + ".");
            System.out.println("  [WARNING] Its activity log could not be confirmed.");
        } catch (NoSuchElementException e) {
            System.out.println("Note creation canceled.");
        } catch (IllegalArgumentException | BankException e) {
            io.error("Could not complete note creation. " + e.getMessage());
        }
    }

    public void viewAccountNotes(ConsoleIO io, Session session) {
        int scope = io.menu("Account notes", new String[] { "Choose an account", "All account notes", "Cancel" });
        if (scope == 3) {
            return;
        }
        Long accountId = null;
        if (scope == 1) {
            Account account = accountPicker.chooseAccount(io, session);
            if (account == null) {
                return;
            }
            accountId = account.getAccountId().longValue();
        }

        List<AccountNote> notes = employeeService.searchAccountNotes(session,
                new NoteSearch(accountId, null, null, null, List.of(), TagMatch.ANY));
        if (notes.isEmpty()) {
            printNotes(notes);
            return;
        }

        int choice = io.menu("Show account notes", new String[] { "Show all in this scope", "Filter notes", "Cancel" });
        switch (choice) {
            case 1 -> printNotes(notes);
            case 2 -> printNotes(filterNotes(io, session, accountId, notes));
        }
    }

    public void listOpenFlags(ConsoleIO io, Session session) {
        io.printAccounts(employeeService.getOpenFlaggedAccounts(session));
    }

    private List<AccountNote> filterNotes(ConsoleIO io, Session session, Long accountId, List<AccountNote> notes) {
        List<String> tags = notes.stream().flatMap(note -> note.getTags().stream()).distinct().sorted().toList();
        String tag = io.chooseFilter("Filter by tag", "Any tag", tags, value -> value);
        Long author = io.chooseEmployeeFilter("Filter by author", notes.stream().map(AccountNote::getEmployeeId).toList());
        ConsoleIO.DateRange dates = io.chooseDateRange();
        return employeeService.searchAccountNotes(session, new NoteSearch(accountId, author, dates.fromInclusive(),
                dates.toExclusive(), tag == null ? List.of() : List.of(tag), TagMatch.ANY));
    }

    private void printNotes(List<AccountNote> notes) {
        if (notes.isEmpty()) {
            System.out.println("  No account notes found.");
            return;
        }
        for (AccountNote note : notes) {
            Long transactionId = note.getRelatedTransactionId();
            String transaction = transactionId == null ? "" : " | Transaction #" + transactionId;
            System.out.printf("  %s | Account #%d | Employee #%d%s%n", ConsoleIO.formatTimestamp(note.getCreatedAt()),
                    note.getAccountId(), note.getEmployeeId(), transaction);
            System.out.println("    Tags: " + String.join(", ", note.getTags()));
            note.getText().lines().forEach(line -> System.out.println("    " + line));
        }
    }

    private Long chooseTransaction(ConsoleIO io, Session session, int accountId) {
        List<Transaction> transactions = employeeService.getAccountHistory(session, accountId);
        if (transactions.isEmpty()) {
            System.out.println("  No transactions found for account #" + accountId + ".");
            return null;
        }

        List<String> options = new ArrayList<>();
        options.add("No linked transaction");
        for (Transaction transaction : transactions) {
            String label = "#" + transaction.getTransactionId() + " " + transaction.getTransactionType()
                    + " " + ConsoleIO.money(transaction.getAmount()) + " - "
                    + ConsoleIO.formatDateTime(transaction.getCreatedAt());
            String description = transaction.getDescription();
            if (description != null && !description.isBlank()) {
                label += " - " + description;
            }
            options.add(label);
        }
        int choice = io.menu("Choose a transaction for account #" + accountId, options.toArray(String[]::new));
        return choice == 1 ? null : transactions.get(choice - 2).getTransactionId().longValue();
    }

    private List<String> chooseTags(ConsoleIO io, Session session, boolean flag) {
        List<String> tags = loadAvailableTags(session);
        Set<String> selected = new LinkedHashSet<>();
        String saveLabel = flag ? "Save flag" : "Save note";
        if (flag) {
            selected.add(AccountNote.SUSPICIOUS_ACTIVITY_TAG);
            tags.remove(AccountNote.SUSPICIOUS_ACTIVITY_TAG);
            System.out.println("  Required tag: " + AccountNote.SUSPICIOUS_ACTIVITY_TAG);
        }

        while (true) {
            List<String> options = new ArrayList<>();
            for (String tag : tags) {
                options.add((selected.contains(tag) ? "[x] " : "[ ] ") + tag);
            }
            options.add("Add custom tags");
            options.add(selected.isEmpty() ? "Save note with general" : saveLabel);
            options.add("Cancel");
            int choice = io.menu("Choose tags (select again to remove)", options.toArray(String[]::new)) - 1;
            if (choice < tags.size()) {
                String tag = tags.get(choice);
                if (!selected.add(tag)) {
                    selected.remove(tag);
                }
            } else if (choice == tags.size()) {
                String customTags = io.readRequired("Custom tags, separated by commas: ");
                for (String value : customTags.split(",")) {
                    String tag = value.strip();
                    if (!tag.isEmpty() && selected.add(tag) && !tags.contains(tag)) {
                        tags.add(tag);
                    }
                }
            } else if (choice == tags.size() + 1) {
                return selected.isEmpty() ? List.of("general") : List.copyOf(selected);
            } else {
                return List.of();
            }
        }
    }

    private List<String> loadAvailableTags(Session session) {
        Set<String> available = new LinkedHashSet<>(
                List.of("general", "wire-transfer", AccountNote.SUSPICIOUS_ACTIVITY_TAG, "customer-contact",
                        "correction", AccountNote.RESOLVED_TAG));
        try {
            available.addAll(employeeService.getAccountNoteTags(session));
        } catch (DataAccessException e) {
            System.out.println("Existing tags are unavailable.");
        }
        return new ArrayList<>(available);
    }
}
