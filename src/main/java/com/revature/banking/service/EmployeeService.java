package com.revature.banking.service;

import com.revature.banking.dao.AccountDAO;
import com.revature.banking.dao.CustomerDAO;
import com.revature.banking.dao.TransactionDAO;
import com.revature.banking.exception.BankException;
import com.revature.banking.exception.RecordNotFoundException;
import com.revature.banking.exception.ValidationException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.Customer;
import com.revature.banking.model.Transaction;

import java.math.BigDecimal;
import java.util.List;

public class EmployeeService {

    private final CustomerDAO customerDAO;
    private final AccountDAO accountDAO;
    private final TransactionDAO transactionDAO;

    public EmployeeService(CustomerDAO customerDAO, AccountDAO accountDAO, TransactionDAO transactionDAO) {
        this.customerDAO = customerDAO;
        this.accountDAO = accountDAO;
        this.transactionDAO = transactionDAO;
    }

    // US-20: partial match on name, username or email
    public List<Customer> searchCustomers(Session session, String searchText) {
        session.requireEmployee();
        return customerDAO.searchCustomers(InputValidator.required(searchText, "Search text"));
    }

    // US-40: log "viewed customer" 
    public Customer getCustomer(Session session, int customerId) {
        session.requireEmployee();
        Customer customer = customerDAO.selectCustomerById(customerId);
        if (customer == null) {
            throw new RecordNotFoundException("Customer " + customerId + " was not found.");
        }
        return customer;
    }

    public List<Account> getCustomerAccounts(Session session, int customerId) {
        getCustomer(session, customerId);
        return accountDAO.selectAccountsByCustomerId(customerId);
    }

    public Account getAccount(Session session, int accountId) {
        session.requireEmployee();
        Account account = accountDAO.selectAccountById(accountId);
        if (account == null) {
            throw new RecordNotFoundException("Account " + accountId + " was not found.");
        }
        return account;
    }

    public List<Transaction> getAccountHistory(Session session, int accountId) {
        getAccount(session, accountId);
        return transactionDAO.selectTransactionsByAccountId(accountId);
    }

    public List<Account> getFrozenAccounts(Session session) {
        session.requireEmployee();
        return accountDAO.selectAccountsByStatus(AccountStatus.FROZEN);
    }

    /*
     * US-22: wire transfer on a customer's behalf. Saved as WIRE_OUT / WIRE_IN with this employee's id.
     * A reason is required (US-23) and is saved as the transaction description
     */
    public Transaction wireTransfer(Session session, int fromAccountId, int toAccountId,
                                    BigDecimal amount, String reason) {
        int employeeId = session.requireEmployee();
        if (fromAccountId == toAccountId) {
            throw new ValidationException("Choose two different accounts.");
        }
        String cleanReason = InputValidator.required(reason, "A reason for the wire transfer");
        BigDecimal cleanAmount = InputValidator.amount(amount);

        Account from = getAccount(session, fromAccountId);
        Account to = getAccount(session, toAccountId);
        AccountService.checkCanTakeMoney(from, cleanAmount);
        if (to.getStatus() == AccountStatus.CLOSED) {
            throw new ValidationException("Account " + toAccountId + " is closed and cannot receive money.");
        }

        if (!transactionDAO.wireTransfer(fromAccountId, toAccountId, cleanAmount, cleanReason, employeeId)) {
            throw new BankException("The wire transfer could not be completed. No money was moved.");
        }
        return transactionDAO.selectLatestTransaction(fromAccountId);
    }

    // US-24: blocks withdrawals and outgoing transfers. 
    public void freezeAccount(Session session, int accountId) {
        Account account = getAccount(session, accountId);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new ValidationException("Only an ACTIVE account can be frozen. Account " + accountId
                    + " is " + account.getStatus() + ".");
        }
        accountDAO.updateAccountStatus(accountId, AccountStatus.FROZEN);
    }

    
    // US-25: unfreeze after review. 
    public void unfreezeAccount(Session session, int accountId, String reason) {
        Account account = getAccount(session, accountId);
        InputValidator.required(reason, "The outcome of the review");
        if (account.getStatus() != AccountStatus.FROZEN) {
            throw new ValidationException("Account " + accountId + " is not frozen.");
        }
        accountDAO.updateAccountStatus(accountId, AccountStatus.ACTIVE);
    }
}

