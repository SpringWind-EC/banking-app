package com.revature.banking.presentation;

import com.revature.banking.model.Account;
import com.revature.banking.model.Customer;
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
        options.add("Search by customer");
        options.add("Cancel");
        int choice = io.menu("Choose an account", options.toArray(String[]::new)) - 1;
        if (choice == accounts.size()) {
            return chooseAccountByCustomer(io, session);
        }
        return choice < accounts.size() ? accounts.get(choice) : null;
    }

    private Account chooseAccountByCustomer(ConsoleIO io, Session session) {
        String search = io.readRequired("Customer first name, last name, username or email: ");
        List<Customer> customers = employeeService.searchCustomers(session, search);
        if (customers.isEmpty()) {
            io.error("No customers matched that search.");
            return null;
        }
        List<String> customerLabels = customers.stream()
                .map(customer -> "#" + customer.getCustomerId() + " " + customer.getFullName()
                        + " (" + customer.getUsername() + ")")
                .toList();
        int customerChoice = chooseIndex(io, "Choose a customer", customerLabels);
        if (customerChoice == customers.size()) {
            return null;
        }

        Customer customer = customers.get(customerChoice);
        List<Account> accounts = employeeService.findAccountsForCustomer(session, customer.getCustomerId());
        if (accounts.isEmpty()) {
            io.error("No accounts found for " + customer.getFullName() + ".");
            return null;
        }
        int accountChoice = chooseIndex(io, "Choose an account", accountLabels(accounts));
        return accountChoice == accounts.size() ? null : accounts.get(accountChoice);
    }

    private static List<String> accountLabels(List<Account> accounts) {
        return accounts.stream()
                .map(account -> "#" + account.getAccountId() + " " + account.getAccountType()
                        + " (" + account.getStatus() + ") - customer #" + account.getCustomerId())
                .toList();
    }

    private static int chooseIndex(ConsoleIO io, String title, List<String> labels) {
        List<String> options = new ArrayList<>(labels);
        options.add("Cancel");
        return io.menu(title, options.toArray(String[]::new)) - 1;
    }
}
