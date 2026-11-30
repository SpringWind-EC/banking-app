package com.revature.banking.service;

import com.revature.banking.exception.AccessDeniedException;

public class Session {
    private final Role role;
    private final int userId;        // customer_id for customers, employee_id for employees
    private final String username;
    private final String displayName;

    Session(Role role, int userId, String username, String displayName) {
        this.role = role;
        this.userId = userId;
        this.username = username;
        this.displayName = displayName;
    }

    public Role getRole() {
        return role;
    }
    public int getUserId() {
        return userId;
    }
    public String getUsername() {
        return username;
    }
    public String getDisplayName() {
        return displayName;
    }

    // returns the customer id, or throws if this user is not a customer
    int requireCustomer() {
        if (role != Role.CUSTOMER) {
            throw new AccessDeniedException("Access denied: this feature is only for customers.");
        }
        return userId;
    }

    // returns the employee id, or throws if this user is not an employee
    int requireEmployee() {
        if (role != Role.EMPLOYEE) {
            throw new AccessDeniedException("Access denied: this feature is only for bank employees.");
        }
        return userId;
    }
}

