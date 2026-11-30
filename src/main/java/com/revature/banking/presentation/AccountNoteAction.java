package com.revature.banking.presentation;

import com.revature.banking.exception.BankException;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.AccountNote;
import com.revature.banking.service.EmployeeService;
import com.revature.banking.service.Session;

import java.util.List;
import java.util.NoSuchElementException;

public class AccountNoteAction {
    private final EmployeeService employeeService;

    public AccountNoteAction(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    public void addAccountNote(ConsoleIO io, Session session) {
        try {
            int accountId = io.readInt("Account ID > ");
            if (accountId <= 0) {
                throw new IllegalArgumentException("Account ID must be a positive whole number.");
            }
            String noteText = io.readRawLine("Note text > ");
            String transaction = io.readLine("Related transaction ID (blank to skip) > ");
            Long transactionId = transaction.isBlank() ? null : parseId(transaction, "Related transaction ID");

            showTagSuggestions(session);
            String tagLine = io.readLine("Enter one or more tags, separated by commas > ");
            if (tagLine.isBlank()) {
                throw new IllegalArgumentException("Enter at least one tag.");
            }
            List<String> tags = List.of(tagLine.split(",", -1));

            String noteId = employeeService.createAccountNote(session, accountId, noteText, transactionId, tags);
            io.success("Saved note " + noteId + ".");
        } catch (NoSuchElementException e) {
            System.out.println("Note creation canceled.");
        } catch (IllegalArgumentException | BankException e) {
            io.error("Could not complete note creation. " + e.getMessage());
        }
    }

    private void showTagSuggestions(Session session) {
        System.out.println("Suggested tags — general, wire-transfer, " + AccountNote.SUSPICIOUS_ACTIVITY_TAG
                + ", customer-contact");
        try {
            List<String> existingTags = employeeService.getAccountNoteTags(session);
            if (!existingTags.isEmpty()) {
                System.out.println("Tags in use — " + String.join(", ", existingTags));
            }
        } catch (DataAccessException e) {
            System.out.println("Existing tags are unavailable.");
        }
        System.out.println("Use existing tags or write your own. Example — wire-transfer, customer-contact");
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
