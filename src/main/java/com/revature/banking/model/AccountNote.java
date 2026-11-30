package com.revature.banking.model;

import java.util.*;
import java.time.*;

public class AccountNote {

    public static final String SUSPICIOUS_ACTIVITY_TAG = "suspicious-activity";
    public static final String RESOLVED_TAG = "resolved";

    long accountId;
    long employeeId;
    String text;
    Instant createdAt;
    Long relatedTransactionId;
    List<String> tags;

    public AccountNote(long accountId, long employeeId,
            String text, Instant createdAt, Long relatedTransactionId,
            List<String> tags) {

        this.accountId = accountId;
        this.employeeId = employeeId;
        this.text = text;
        this.createdAt = createdAt;
        this.relatedTransactionId = relatedTransactionId;
        this.tags = new ArrayList<>(tags);
    }

    public long getAccountId() {
        return accountId;
    }

    public void setAccountId(long accountId) {
        this.accountId = accountId;
    }

    public long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(long employeeId) {
        this.employeeId = employeeId;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Long getRelatedTransactionId() {
        return relatedTransactionId;
    }

    public void setRelatedTransactionId(Long relatedTransactionId) {
        this.relatedTransactionId = relatedTransactionId;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = (tags == null ? new ArrayList<>() : new ArrayList<>(tags));
    }

    public boolean isFlag() {
        return tags.contains(SUSPICIOUS_ACTIVITY_TAG);
    }
}
