package com.revature.banking.service;

import com.revature.banking.dao.AccountDAO;
import com.revature.banking.dao.TransactionDAO;
import com.revature.banking.exception.AccountNotActiveException;
import com.revature.banking.exception.BankException;
import com.revature.banking.exception.InsufficientFundsException;
import com.revature.banking.exception.RecordNotFoundException;
import com.revature.banking.exception.ValidationException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.AccountType;
import com.revature.banking.model.Transaction;
import com.revature.banking.model.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class AccountService {

    private final AccountDAO accountDAO;
    private final TransactionDAO transactionDAO;

    public AccountService(AccountDAO accountDAO, TransactionDAO transactionDAO) {
        this.accountDAO = accountDAO;
        this.transactionDAO = transactionDAO;
    }

    // US-05, US-06: new accounts start active with a $0.00 balance
    public void openAccount(Session session, AccountType type) {
        int customerId = session.requireCustomer();
        if (type == null) {
            throw new ValidationException("Choose checking or savings.");
        }
        Account account = new Account(null, customerId, type, new BigDecimal("0.00"),
                AccountStatus.ACTIVE, LocalDateTime.now());
        accountDAO.insertAccount(account);
    }

    // US-07
    public List<Account> getMyAccounts(Session session) {
        int customerId = session.requireCustomer();
        return accountDAO.selectAccountsByCustomerId(customerId);
    }

    // US-08
    public Account getMyAccount(Session session, int accountId) {
        int customerId = session.requireCustomer();
        Account account = accountDAO.selectAccountById(accountId);
        // someone else's account gets the same message as a missing one
        if (account == null || account.getCustomerId() != customerId) {
            throw new RecordNotFoundException("You don't have an account with number " + accountId + ".");
        }
        return account;
    }

    // US-09: only active accounts with a $0.00 balance can be closed
    public void closeAccount(Session session, int accountId) {
        Account account = getMyAccount(session, accountId);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw notActive(account);
        }
        if (account.getBalance().compareTo(BigDecimal.ZERO) != 0) {
            throw new ValidationException("Account " + accountId + " still has a balance. "
                    + "Withdraw or transfer the money before closing it.");
        }
        accountDAO.updateAccountStatus(accountId, AccountStatus.CLOSED);
    }

    // US-10: deposits are allowed on only active and frozen accounts
    public void deposit(Session session, int accountId, BigDecimal amount, String description) {
        Account account = getMyAccount(session, accountId);
        BigDecimal cleanAmount = InputValidator.amount(amount);
        if (account.getStatus() == AccountStatus.CLOSED) {
            throw notActive(account);
        }
        if (!transactionDAO.deposit(accountId, cleanAmount, InputValidator.optional(description), null)) {
            throw new BankException("The deposit could not be completed. Please try again.");
        }
    }

    // US-11, US-12, US-26
    public void withdraw(Session session, int accountId, BigDecimal amount, String description) {
        Account account = getMyAccount(session, accountId);
        BigDecimal cleanAmount = InputValidator.amount(amount);
        checkCanTakeMoney(account, cleanAmount);
        if (!transactionDAO.withdraw(accountId, cleanAmount, InputValidator.optional(description), null)) {
            throw new BankException("The withdrawal could not be completed. Please try again.");
        }
    }

    // US-13, US-14, US-15: the DAO moves the money in one JDBC transaction
    public void transfer(Session session, int fromAccountId, int toAccountId, BigDecimal amount,
                         String description) {
        if (fromAccountId == toAccountId) {
            throw new ValidationException("Choose two different accounts.");
        }
        Account from = getMyAccount(session, fromAccountId);
        BigDecimal cleanAmount = InputValidator.amount(amount);
        checkCanTakeMoney(from, cleanAmount);

        Account to = accountDAO.selectAccountById(toAccountId);
        if (to == null) {
            throw new RecordNotFoundException("Account " + toAccountId + " does not exist.");
        }
        if (to.getStatus() == AccountStatus.CLOSED) {
            throw new ValidationException("Account " + toAccountId + " is closed and cannot receive money.");
        }
        if (!transactionDAO.transfer(fromAccountId, toAccountId, cleanAmount, InputValidator.optional(description))) {
            throw new BankException("The transfer could not be completed. No money was moved.");
        }
    }

    // US-16, US-18: newest first
    public List<Transaction> getHistory(Session session, int accountId) {
        getMyAccount(session, accountId);
        return transactionDAO.selectTransactionsByAccountId(accountId);
    }

    // US-17: filter by type
    public List<Transaction> getHistoryByType(Session session, int accountId, TransactionType type) {
        getMyAccount(session, accountId);
        return transactionDAO.selectTransactionsByType(accountId, type);
    }

    // US-17: filter by date range (both days included)
    public List<Transaction> getHistoryBetween(Session session, int accountId, LocalDate from, LocalDate to) {
        getMyAccount(session, accountId);
        if (from.isAfter(to)) {
            throw new ValidationException("The start date must be on or before the end date.");
        }
        return transactionDAO.selectTransactionsBetween(accountId, from.atStartOfDay(), to.atTime(23, 59, 59));
    }

    // money can only leave an active account with enough money
    static void checkCanTakeMoney(Account account, BigDecimal amount) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw notActive(account);
        }
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient funds: account " + account.getAccountId()
                    + " has $" + account.getBalance() + " available.");
        }
    }

    // US-26: a clear message for frozen accounts
    static AccountNotActiveException notActive(Account account) {
        if (account.getStatus() == AccountStatus.FROZEN) {
            return new AccountNotActiveException("Account " + account.getAccountId()
                    + " is frozen. Please contact the bank.");
        }
        return new AccountNotActiveException("Account " + account.getAccountId() + " is closed.");
    }
}

