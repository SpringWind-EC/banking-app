package com.revature.banking.dao.mongo;

import com.mongodb.MongoException;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.Sorts;
import com.revature.banking.dao.ActivityLogDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.LogSearch;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.bson.Document;
import org.bson.conversions.Bson;

public class MongoActivityLogDAO implements ActivityLogDAO {

    private final MongoCollection<Document> activityLogs;

    public MongoActivityLogDAO(MongoDatabase database) {
        this.activityLogs = database.getCollection("activityLogs");
    }

    @Override
    public String createAcctivityLog(ActivityLog activityLog) {
        if (activityLog == null) {
            throw new IllegalArgumentException("Activity log is required");
        }

        Long employeeId = activityLog.getEmployeeId();
        Action actionType = activityLog.getActionType();
        Long accountId = activityLog.getAccountId();
        Long customerId = activityLog.getCustomerId();
        Instant occurredAt = activityLog.getOccurredAt();
        String details = activityLog.getDetails();

        if (employeeId == null || employeeId <= 0) {
            throw new IllegalArgumentException("Employee ID must be positive");
        }
        if (actionType == null) {
            throw new IllegalArgumentException("Action type is required");
        }
        if (accountId == null && customerId == null) {
            throw new IllegalArgumentException("An account ID or customer ID is required");
        }
        if (accountId != null && accountId <= 0) {
            throw new IllegalArgumentException("Account ID must be positive");
        }
        if (customerId != null && customerId <= 0) {
            throw new IllegalArgumentException("Customer ID must be positive");
        }
        if (occurredAt == null) {
            throw new IllegalArgumentException("Occurrence timestamp is required");
        }
        if (details == null || details.isBlank()) {
            throw new IllegalArgumentException("Activity log details are required");
        }

        Document document = new Document("employeeId", employeeId)
                .append("actionType", actionType.name())
                .append("occurredAt", occurredAt)
                .append("details", details);
        if (accountId != null) {
            document.append("accountId", accountId);
        }
        if (customerId != null) {
            document.append("customerId", customerId);
        }

        try {
            activityLogs.insertOne(document);
            return document.getObjectId("_id").toHexString();
        } catch (MongoException e) {
            throw new DataAccessException("Failed to create activity Log", e);
        }
    }

    @Override
    public List<ActivityLog> searchLogs(LogSearch search) {
        List<Bson> filters = new ArrayList<>();

        if (search.employeeId() != null) {
            filters.add(Filters.eq("employeeId", search.employeeId()));
        }
        if (search.actionType() != null) {
            filters.add(Filters.eq("actionType", search.actionType().name()));
        }
        if (search.fromInclusive() != null) {
            filters.add(Filters.gte("occurredAt", Date.from(search.fromInclusive())));
        }
        if (search.toExclusive() != null) {
            filters.add(Filters.lt("occurredAt", Date.from(search.toExclusive())));
        }
        if (search.accountId() != null) {
            filters.add(Filters.eq("accountId", search.accountId()));
        }
        if (search.customerId() != null) {
            filters.add(Filters.eq("customerId", search.customerId()));
        }

        Bson query = filters.isEmpty() ? new Document() : Filters.and(filters);
        try {
            return activityLogs.find(query)
                    .sort(Sorts.descending("occurredAt"))
                    .map(this::documentToActivityLog)
                    .into(new ArrayList<>());
        } catch (MongoException e) {
            throw new DataAccessException("Failed to search activity logs", e);
        }
    }

    private ActivityLog documentToActivityLog(Document document) {
        return new ActivityLog(
                document.getLong("employeeId"),
                Action.valueOf(document.getString("actionType")),
                document.getLong("accountId"),
                document.getLong("customerId"),
                document.getDate("occurredAt").toInstant(),
                document.getString("details"));
    }

    public void ensureIndexes() {
        activityLogs.createIndex(Indexes.compoundIndex(
                Indexes.ascending("accountId"),
                Indexes.descending("occurredAt")));
    }
}
