package com.revature.banking.dao.mongo;

import com.mongodb.MongoException;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.Sorts;
import com.revature.banking.dao.AccountNoteDAO;
import com.revature.banking.dao.ActivityLogDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.exception.NoteAuditException;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.NoteSearch.TagMatch;
import org.bson.Document;
import org.bson.conversions.Bson;

import java.time.Instant;
import java.util.*;

import static com.revature.banking.model.AccountNote.RESOLVED_TAG;
import static com.revature.banking.model.AccountNote.SUSPICIOUS_ACTIVITY_TAG;

public class MongoAccountNoteDAO implements AccountNoteDAO {

    private final MongoCollection<Document> accountNotes;

    private final ActivityLogDAO activityLogDAO;

    public MongoAccountNoteDAO(MongoDatabase database) {
        this(database, new MongoActivityLogDAO(database));
    }

    MongoAccountNoteDAO(MongoDatabase database, ActivityLogDAO activityLogDAO) {
        this.accountNotes = database.getCollection("accountNotes");
        this.activityLogDAO = activityLogDAO;
    }

    @Override
    public String createAccountNote(AccountNote accountNote) {
        List<String> tags = accountNote.getTags();
        if (tags.isEmpty()) {
            throw new IllegalArgumentException("At least one tag is required");
        }

        Document document = new Document("accountId", accountNote.getAccountId())
                .append("employeeId", accountNote.getEmployeeId())
                .append("text", accountNote.getText())
                .append("createdAt", accountNote.getCreatedAt())
                .append("tags", tags);

        if (accountNote.getRelatedTransactionId() != null) {
            document.append("relatedTransactionId", accountNote.getRelatedTransactionId());
        }

        String noteId;
        try {
            var result = accountNotes.insertOne(document);
            noteId = result.getInsertedId().asObjectId().getValue().toHexString();
        } catch (MongoException e) {
            throw new DataAccessException("Failed to create account note", e);
        }

        try {
            addActivityLog(accountNote, noteId);
        } catch (DataAccessException e) {
            throw new NoteAuditException(noteId, e);
        }
        return noteId;
    }

    @Override
    public List<AccountNote> getAccountNote() {
        try {
            return accountNotes.find().sort(Sorts.descending("createdAt"))
                    .map(this::documentToAccountNote).into(new ArrayList<>());
        } catch (MongoException e) {
            throw new DataAccessException("Failed to retrieve account notes", e);
        }
    }

    @Override
    public List<AccountNote> getAccountNoteById(Long id) {
        try {
            return accountNotes.find(Filters.eq("accountId", id)).sort(Sorts.descending("createdAt"))
                    .map(this::documentToAccountNote).into(new ArrayList<>());
        } catch (MongoException e) {
            throw new DataAccessException("Failed to retrieve account note", e);
        }
    }

    @Override
    public List<AccountNote> getAccountNoteByTag(String... tags) {
        if (tags.length == 0) {
            return List.of();
        }
        return searchNotes(new NoteSearch(null, null, null, null, List.of(tags), TagMatch.ANY));
    }

    @Override
    public List<AccountNote> searchNotes(NoteSearch search) {
        List<Bson> filters = new ArrayList<>();

        if (search.accountId() != null) {
            filters.add(Filters.eq("accountId", search.accountId()));
        }
        if (search.employeeId() != null) {
            filters.add(Filters.eq("employeeId", search.employeeId()));
        }
        if (search.fromInclusive() != null) {
            filters.add(Filters.gte("createdAt", Date.from(search.fromInclusive())));
        }
        if (search.toExclusive() != null) {
            filters.add(Filters.lt("createdAt", Date.from(search.toExclusive())));
        }
        if (!search.tags().isEmpty()) {
            filters.add(search.match() == TagMatch.ALL
                    ? Filters.all("tags", search.tags())
                    : Filters.in("tags", search.tags()));
        }

        Bson query = filters.isEmpty() ? new Document() : Filters.and(filters);
        try {
            return accountNotes.find(query)
                    .sort(Sorts.descending("createdAt"))
                    .map(this::documentToAccountNote)
                    .into(new ArrayList<>());
        } catch (MongoException e) {
            throw new DataAccessException("Failed to search account notes", e);
        }
    }

    @Override
    public List<String> findDistinctTags() {
        try {
            List<String> tags = accountNotes.distinct("tags", String.class).into(new ArrayList<>());
            tags.removeIf(tag -> tag == null || tag.isBlank());
            tags.sort(String::compareTo);
            return tags;
        } catch (MongoException e) {
            throw new DataAccessException("Failed to list note tags", e);
        }
    }

    @Override
    public List<Long> findOpenFlag() {
        List<AccountNote> notes = getAccountNoteByTag(SUSPICIOUS_ACTIVITY_TAG, RESOLVED_TAG);
        Map<Long, Instant> latestFlags = new LinkedHashMap<>();
        Map<Long, Instant> latestResolutions = new HashMap<>();

        for (AccountNote note : notes) {
            long accountId = note.getAccountId();
            Instant createdAt = note.getCreatedAt();

            if (note.isFlag()) {
                latestFlags.putIfAbsent(accountId, createdAt);
            }
            if (note.getTags().contains(RESOLVED_TAG)) {
                latestResolutions.putIfAbsent(accountId, createdAt);
            }
        }

        List<Long> openAccounts = new ArrayList<>();
        for (Map.Entry<Long, Instant> flag : latestFlags.entrySet()) {
            Instant resolvedAt = latestResolutions.get(flag.getKey());
            if (resolvedAt == null || !resolvedAt.isAfter(flag.getValue())) {
                openAccounts.add(flag.getKey());
            }
        }

        return openAccounts;
    }

    private AccountNote documentToAccountNote(Document document) {
        return new AccountNote(
                document.getLong("accountId"),
                document.getLong("employeeId"),
                document.getString("text"),
                document.getDate("createdAt").toInstant(),
                document.getLong("relatedTransactionId"),
                document.getList("tags", String.class, List.of()));
    }

    public void addActivityLog(AccountNote note, String noteId) {
        ActivityLog log = new ActivityLog(note.getEmployeeId(), Action.CREATING_NOTES, note.getAccountId(), null,
                Instant.now(), "Created account note " + noteId);
        activityLogDAO.createAcctivityLog(log);
    }

    public void ensureIndexes() {
        accountNotes.createIndex(Indexes.ascending("tags"));
        accountNotes.createIndex(Indexes.compoundIndex(
                Indexes.ascending("accountId"), Indexes.descending("createdAt")));
    }
}
