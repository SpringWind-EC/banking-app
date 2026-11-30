package com.revature.banking.service;

import com.revature.banking.dao.AccountNoteDAO;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;

import java.time.Instant;
import java.util.*;

public class AccountNoteService {

    private final AccountNoteDAO accountNoteDAO;

    public AccountNoteService(AccountNoteDAO accountNoteDAO) {
        this.accountNoteDAO = accountNoteDAO;
    }

    public String createAccountNote(long accountId, long employeeId,
            String text, Instant createdAt, Long relatedTransactionId,
            List<String> tags) {

        if (accountId <= 0) {
            throw new IllegalArgumentException("Invalid account ID: " + accountId);
        }
        if (employeeId <= 0) {
            throw new IllegalArgumentException("Invalid employee ID: " + employeeId);
        }
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Text cannot be null or empty");
        }
        if (createdAt == null) {
            throw new IllegalArgumentException("CreatedAt cannot be null");
        }
        if (tags == null || tags.isEmpty()) {
            throw new IllegalArgumentException("At least one tag is required");
        }

        AccountNote note = new AccountNote(accountId, employeeId, text, createdAt, relatedTransactionId,
                normalizeTags(tags));
        return accountNoteDAO.createAccountNote(note);
    }

    public List<AccountNote> getAccountNotes() {
        return accountNoteDAO.getAccountNote();
    }

    public List<AccountNote> getAccountNotesByAccountId(long accountId) {
        if (accountId <= 0) {
            throw new IllegalArgumentException("Invalid account ID: " + accountId);
        }
        return accountNoteDAO.getAccountNoteById(accountId);
    }

    public List<AccountNote> getAccountNotesByTag(String... tags) {
        if (tags == null || tags.length == 0) {
            return List.of();
        }

        List<String> normalizedTags = normalizeTags(Arrays.asList(tags));
        return accountNoteDAO.getAccountNoteByTag(normalizedTags.toArray(String[]::new));
    }

    public List<AccountNote> searchAccountNotes(NoteSearch search) {
        List<String> normalizedTags = normalizeTags(search.tags());
        NoteSearch normalizedSearch = new NoteSearch(
                search.accountId(),
                search.employeeId(),
                search.fromInclusive(),
                search.toExclusive(),
                normalizedTags,
                search.match());

        return accountNoteDAO.searchNotes(normalizedSearch);
    }

    public List<String> findDistinctTags() {
        return accountNoteDAO.findDistinctTags();
    }

    public List<Long> findOpenFlag() {
        return accountNoteDAO.findOpenFlag();
    }

    private static List<String> normalizeTags(List<String> tags) {
        Set<String> normalizedTags = new LinkedHashSet<>();

        for (String tag : tags) {
            if (tag == null) {
                throw new IllegalArgumentException("Tag must contain a letter or number");
            }

            String normalized = tag.strip()
                    .toLowerCase(Locale.ROOT)
                    .replaceAll("[^\\p{L}\\p{N}]+", "-")
                    .replaceAll("^-|-$", "");

            if (normalized.isEmpty()) {
                throw new IllegalArgumentException("Tag must contain a letter or number");
            }

            normalizedTags.add(normalized);
        }

        return new ArrayList<>(normalizedTags);
    }
}
