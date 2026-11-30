package com.revature.banking.service;

import com.revature.banking.exception.ValidationException;

import java.math.BigDecimal;


public class InputValidator {

    public static final int MIN_PASSWORD_LENGTH = 8;

    public static String required(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new ValidationException(fieldName + " is required.");
        }
        return value.trim();
    }

    public static String optional(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    // usernames: 3-50 characters, letters, digits or underscore, no spaces
    public static String username(String value) {
        String username = required(value, "Username");
        if (username.length() < 3 || username.length() > 50) {
            throw new ValidationException("Username must be 3 to 50 characters long.");
        }
        for (char c : username.toCharArray()) {
            if (!Character.isLetterOrDigit(c) && c != '_') {
                throw new ValidationException("Username can only contain letters, numbers and _.");
            }
        }
        return username;
    }

    // passwords: at least 8 characters, with at least one letter and one number
    public static void password(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new ValidationException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (char c : password.toCharArray()) {
            if (Character.isLetter(c)) {
                hasLetter = true;
            }
            if (Character.isDigit(c)) {
                hasDigit = true;
            }
        }
        if (!hasLetter || !hasDigit) {
            throw new ValidationException("Password must contain at least one letter and one number.");
        }
    }

    // email: must contain an @ with text before it, and a dot after it
    public static String email(String value) {
        String email = required(value, "Email");
        int at = email.indexOf('@');
        if (at < 1 || email.indexOf('.', at) == -1 || email.contains(" ")) {
            throw new ValidationException("Please enter a valid email address, e.g. name@example.com.");
        }
        return email;
    }

    public static BigDecimal parseAmount(String value) {
        String text = required(value, "Amount").replace("$", "");
        BigDecimal amount;
        try {
            amount = new BigDecimal(text);
        } catch (NumberFormatException e) {
            throw new ValidationException("Enter an amount like 25 or 25.50.");
        }
        return amount(amount);
    }

    // checks an amount: greater than 0, at most 2 decimal places
    public static BigDecimal amount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("Amount must be greater than $0.00.");
        }
        if (amount.scale() > 2) {
            throw new ValidationException("Amount cannot have more than 2 decimal places.");
        }
        return amount;
    }
}
