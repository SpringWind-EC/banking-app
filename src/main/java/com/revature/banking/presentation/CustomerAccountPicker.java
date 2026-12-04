package com.revature.banking.presentation;

import com.revature.banking.model.Account;
import com.revature.banking.service.AccountService;
import com.revature.banking.service.Session;

import java.util.ArrayList;
import java.util.List;


final class CustomerAccountPicker {
    private final AccountService accountService;

    CustomerAccountPicker(AccountService accountService) {
        this.accountService = accountService;
    }

    // returns the chosen account, or null if the customer has no accounts or picks Cancel
    Account chooseMyAccount(ConsoleIO io, Session session, String title) {
        List<Account> accounts = accountService.getMyAccounts(session);
        if (accounts.isEmpty()) {
            io.error("You don't have any accounts yet. Open one first.");
            return null;
        }

        List<String> options = accountLabels(accounts);
        options.add("Cancel");
        int choice = io.menu(title, options.toArray(String[]::new)) - 1;
        return choice < accounts.size() ? accounts.get(choice) : null;
    }

    
    Integer chooseTransferDestination(ConsoleIO io, Session session, int fromAccountId) {
        List<Account> myOtherAccounts = new ArrayList<>();
        for (Account account : accountService.getMyAccounts(session)) {
            if (account.getAccountId() != fromAccountId) {
                myOtherAccounts.add(account);
            }
        }

        List<String> options = accountLabels(myOtherAccounts);
        options.add("Another customer's account");
        options.add("Cancel");
        int choice = io.menu("Transfer to", options.toArray(String[]::new)) - 1;

        if (choice < myOtherAccounts.size()) {
            return myOtherAccounts.get(choice).getAccountId();
        }
        if (choice == myOtherAccounts.size()) {
            return io.readInt("Other customer's account #: ");
        }
        return null;
    }

    // ex. "#4 CHECKING (ACTIVE) - $200.00"
    private static List<String> accountLabels(List<Account> accounts) {
        List<String> labels = new ArrayList<>();
        for (Account account : accounts) {
            labels.add("#" + account.getAccountId() + " " + account.getAccountType()
                    + " (" + account.getStatus() + ") - " + ConsoleIO.money(account.getBalance()));
        }
        return labels;
    }
}
