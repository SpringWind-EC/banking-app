package com.revature.banking.model;

public enum TransactionType {
    DEPOSIT,
    WITHDRAWAL,
    TRANSFER_IN,
    TRANSFER_OUT,
    WIRE_IN,
    WIRE_OUT;

    // true if this type adds money to the account
    public boolean isCredit() {
        return this == DEPOSIT || this == TRANSFER_IN || this == WIRE_IN;
    }
}
