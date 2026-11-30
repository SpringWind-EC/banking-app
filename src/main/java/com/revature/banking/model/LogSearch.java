package com.revature.banking.model;

import java.time.Instant;

import com.revature.banking.model.ActivityLog.Action;

public record LogSearch(
        Long employeeId,
        Action actionType,
        Instant fromInclusive,
        Instant toExclusive,
        Long accountId,
        Long customerId) {

    public LogSearch {
    }
}
