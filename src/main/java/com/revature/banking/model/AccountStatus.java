package com.revature.banking.model;

// Active - normal use
// Frozen - set by an employee: no withdrawls or outgoing transfers (US-24)
// Closed - balance must be zero
public enum AccountStatus {
    ACTIVE, 
    FROZEN,
    CLOSED
}
