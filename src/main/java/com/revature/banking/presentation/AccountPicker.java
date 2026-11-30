package com.revature.banking.presentation;

import com.revature.banking.model.Account;
import com.revature.banking.service.EmployeeService;
import com.revature.banking.service.Session;

import java.util.ArrayList;
import java.util.List;

final class AccountPicker {
    private final EmployeeService employeeService;

    AccountPicker(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    Account chooseAccount(ConsoleIO io, Session session) {
        List<Account> accounts = employeeService.listAccountsForSelection(session);
        if (accounts.isEmpty()) {
            io.error("No accounts are available.");
            return null;
        }

        List<String> options = new ArrayList<>(accountLabels(accounts));
        options.add("Cancel");
        int choice = io.menu("Choose an account", options.toArray(String[]::new)) - 1;
        return choice == accounts.size() ? null : accounts.get(choice);
    }

    private static List<String> accountLabels(List<Account> accounts) {
        return accounts.stream()
                .map(account -> "#" + account.getAccountId() + " " + account.getAccountType()
                        + " (" + account.getStatus() + ") - customer #" + account.getCustomerId())
                .toList();
    }
}
