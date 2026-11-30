package com.revature.banking.exception;

public class AccountNotActiveException extends BankException {

    public AccountNotActiveException(String message) {
        super(message);
    }
}
