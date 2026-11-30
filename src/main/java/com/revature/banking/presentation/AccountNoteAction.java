package com.revature.banking.presentation;

import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.AccountNote;
import com.revature.banking.service.AccountNoteService;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;

public class AccountNoteAction {
    private final AccountNoteService noteService;

    public AccountNoteAction(AccountNoteService noteService) {
        this.noteService = noteService;
    }

    public void addAccountNote(Scanner scanner) {
        System.out.println("Add Account Note");

        try {
            long accountId = parseId(readLine(scanner, "Account ID"), "Account ID");
            long employeeId = parseId(readLine(scanner, "Employee ID"), "Employee ID");
            String noteText = readLine(scanner, "Note text");
            String transaction = readLine(scanner, "Related transaction ID (blank to skip)");
            Long transactionId = transaction.isBlank() ? null : parseId(transaction, "Related transaction ID");

            showTagSuggestions();
            String tagLine = readLine(scanner, "Enter one or more tags, separated by commas");
            if (tagLine.isBlank()) {
                throw new IllegalArgumentException("Enter at least one tag.");
            }
            List<String> tags = List.of(tagLine.split(",", -1));

            String noteId = noteService.createAccountNote(
                    accountId, employeeId, noteText, Instant.now(), transactionId, tags);
            System.out.println("Saved note " + noteId + ".");
        } catch (NoSuchElementException e) {
            System.out.println("Note creation canceled.");
        } catch (IllegalArgumentException | DataAccessException e) {
            System.out.println("Could not complete note creation. " + e.getMessage());
        }
    }

    private void showTagSuggestions() {
        System.out.println("Suggested tags — general, wire-transfer, " + AccountNote.SUSPICIOUS_ACTIVITY_TAG
                + ", customer-contact");
        try {
            List<String> existingTags = noteService.findDistinctTags();
            if (!existingTags.isEmpty()) {
                System.out.println("Tags in use — " + String.join(", ", existingTags));
            }
        } catch (DataAccessException e) {
            System.out.println("Existing tags are unavailable.");
        }
        System.out.println("Use existing tags or write your own. Example — wire-transfer, customer-contact");
    }

    private static String readLine(Scanner scanner, String prompt) {
        System.out.print(prompt + " > ");
        return scanner.nextLine();
    }

    private static long parseId(String input, String label) {
        String message = label + " must be a positive whole number.";
        long id;
        try {
            id = Long.parseLong(input.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(message, e);
        }
        if (id <= 0) {
            throw new IllegalArgumentException(message);
        }
        return id;
    }
}
