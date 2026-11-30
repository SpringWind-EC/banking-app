package com.revature.banking.model;

import java.time.*;
import java.util.*;

public class ActivityLog {

    public enum Action {
        WIRE_TRANSFERS, FREEZING, UNFREEZING, CREATING_NOTES, VIEWING_CUSTOMER_ACCOUNTS
    }

    Long employeeId;
    Action actionType;
    Long accountId;
    Long customerId;
    Instant occurredAt;
    String details;

    public ActivityLog(Long employeeId, Action actionType, Long accountId,
            Long customerId, Instant occurredAt, String details) {
        this.employeeId = employeeId;
        this.actionType = actionType;
        this.accountId = accountId;
        this.customerId = customerId;
        this.occurredAt = occurredAt;
        this.details = details;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public Action getActionType() {
        return actionType;
    }

    public void setActionType(Action actionType) {
        this.actionType = actionType;
    }

    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }

    public String getDetails() {
        return details;
    }

    public void setDetails(String details) {
        this.details = details;
    }
}
