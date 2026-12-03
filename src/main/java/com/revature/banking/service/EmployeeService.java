package com.revature.banking.service;

import com.revature.banking.dao.AccountDAO;
import com.revature.banking.dao.CustomerDAO;
import com.revature.banking.dao.TransactionDAO;
import com.revature.banking.exception.BankException;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.exception.NoteAuditException;
import com.revature.banking.exception.RecordNotFoundException;
import com.revature.banking.exception.ValidationException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountNote;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;

import com.revature.banking.model.Customer;
import com.revature.banking.model.LogSearch;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.Transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class EmployeeService {

    private final CustomerDAO customerDAO;
    private final AccountDAO accountDAO;
    private final TransactionDAO transactionDAO;
    private final AccountNoteService accountNoteService;
    private final ActivityLogService activityLogService;

    public EmployeeService(CustomerDAO customerDAO, AccountDAO accountDAO, TransactionDAO transactionDAO,
            AccountNoteService accountNoteService, ActivityLogService activityLogService) {
        this.customerDAO = customerDAO;
        this.accountDAO = accountDAO;
        this.transactionDAO = transactionDAO;
        this.accountNoteService = accountNoteService;
        this.activityLogService = activityLogService;
    }

    public record WireTransferResult(Transaction transaction, List<String> warnings) {
    }

    public Customer getFirstCustomer(Session session) {
        session.requireEmployee();
        Customer customer = customerDAO.selectFirstCustomer();
        if (customer == null) {
            throw new RecordNotFoundException("No customers found.");
        }
        return customer;
    }

    public List<Customer> listCustomerExamples(Session session, int limit) {
        session.requireEmployee();
        return customerDAO.selectFirstCustomers(limit);
    }

    // US-20: partial match on name, username or email
    public List<Customer> searchCustomers(Session session, String searchText) {
        session.requireEmployee();
        String search = InputValidator.required(searchText, "Search text").replaceAll("\\s+", " ");
        return customerDAO.searchCustomers(search);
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
        List<Account> accounts = findAccountsForCustomer(session, customerId);
        if (accounts.isEmpty()) {
            throw new RecordNotFoundException("No accounts found for customer " + customerId);
        }
        activityLogService
                .createActivityLog(new ActivityLog((long) session.getUserId(), Action.VIEWING_CUSTOMER_ACCOUNTS, null,
                        (long) customerId, Instant.now(), "Viewed customer info >" + customerId));
        return accounts;
    }

    public List<Account> findAccountsForCustomer(Session session, int customerId) {
        getCustomer(session, customerId);
        return accountDAO.selectAccountsByCustomerId(customerId);
    }

    public List<Account> listAccountsForSelection(Session session) {
        session.requireEmployee();
        return accountDAO.selectAllAccounts();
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

    public String createAccountNote(Session session, int accountId, String text,
            Long relatedTransactionId, List<String> tags) {
        getAccount(session, accountId);
        if (relatedTransactionId != null) {
            if (relatedTransactionId <= 0) {
                throw new ValidationException("Related transaction ID must be a positive whole number.");
            }
            Transaction transaction = transactionDAO.selectTransactionById(relatedTransactionId);
            if (transaction == null || !Integer.valueOf(accountId).equals(transaction.getAccountId())) {
                throw new ValidationException("Transaction #" + relatedTransactionId
                        + " was not found on account #" + accountId + ".");
            }
        }

        return accountNoteService.createAccountNote(accountId, session.getUserId(), text,
                Instant.now(), relatedTransactionId, tags);
    }

    public List<String> getAccountNoteTags(Session session) {
        session.requireEmployee();
        return accountNoteService.findDistinctTags();
    }

    public List<AccountNote> searchAccountNotes(Session session, NoteSearch search) {
        session.requireEmployee();
        return accountNoteService.searchAccountNotes(search);
    }

    public List<ActivityLog> searchActivityLogs(Session session, LogSearch search) {
        session.requireEmployee();
        return activityLogService.searchLogs(search);
    }

    public List<Account> getOpenFlaggedAccounts(Session session) {
        session.requireEmployee();
        List<Account> accounts = new ArrayList<>();
        for (long accountId : accountNoteService.findOpenFlag()) {
            if (accountId > 0 && accountId <= Integer.MAX_VALUE) {
                Account account = accountDAO.selectAccountById((int) accountId);
                if (account != null) {
                    accounts.add(account);
                }
            }
        }
        return accounts;
    }

    public List<Account> getFrozenAccounts(Session session) {
        session.requireEmployee();
        return accountDAO.selectAccountsByStatus(AccountStatus.FROZEN);
    }

    /*
     * US-22: wire transfer on a customer's behalf. Saved as WIRE_OUT / WIRE_IN with
     * this employee's id.
     * A reason is required (US-23) and is saved as the transaction description
     */
    public WireTransferResult wireTransfer(Session session, int fromAccountId, int toAccountId,
            BigDecimal amount, String reason) {
        int employeeId = session.requireEmployee();
        if (fromAccountId == toAccountId) {
            throw new ValidationException("Choose two different accounts.");
        }

        String noteText = InputValidator.required(reason, "Wire reason and requester");
        BigDecimal cleanAmount = InputValidator.amount(amount);
        Account from = getAccount(session, fromAccountId);
        Account to = getAccount(session, toAccountId);
        AccountService.checkCanTakeMoney(from, cleanAmount);
        if (to.getStatus() == AccountStatus.CLOSED) {
            throw new ValidationException("Account " + toAccountId + " is closed and cannot receive money.");
        }

        Transaction outgoing = transactionDAO.wireTransfer(
                fromAccountId, toAccountId, cleanAmount, noteText, employeeId);
        if (outgoing == null) {
            throw new BankException("The wire transfer could not be completed. No money was moved.");
        }

        long transactionId = outgoing.getTransactionId();
        Instant occurredAt = Instant.now();
        List<String> warnings = new ArrayList<>();

        try {
            accountNoteService.createAccountNote(fromAccountId, employeeId, noteText,
                    occurredAt, transactionId, List.of("wire-transfer"));
        } catch (NoteAuditException e) {
            warnings.add(e.getMessage());
        } catch (DataAccessException e) {
            warnings.add("Could not confirm the wire note and its note-creation audit. "
                    + "Check the account notes before re-entering the note.");
        }

        String wireReference = "Wire #" + transactionId;
        logWireTransfer(new ActivityLog((long) employeeId, Action.WIRE_TRANSFERS, (long) fromAccountId,
                null, occurredAt, wireReference + " to account #" + toAccountId), warnings);
        logWireTransfer(new ActivityLog((long) employeeId, Action.WIRE_TRANSFERS, (long) toAccountId,
                null, occurredAt, wireReference + " from account #" + fromAccountId), warnings);

        return new WireTransferResult(outgoing, List.copyOf(warnings));
    }

    private void logWireTransfer(ActivityLog log, List<String> warnings) {
        try {
            activityLogService.createActivityLog(log);
        } catch (DataAccessException e) {
            warnings.add("Could not confirm the wire-transfer activity log for account #" + log.getAccountId() + ".");
        }
    }

    // US-24: blocks withdrawals and outgoing transfers.
    public List<String> freezeAccount(Session session, int accountId) {
        Account account = getAccount(session, accountId);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new ValidationException("Only an ACTIVE account can be frozen. Account " + accountId
                    + " is " + account.getStatus() + ".");
        }
        if (!accountDAO.updateAccountStatusIfCurrent(accountId, AccountStatus.ACTIVE, AccountStatus.FROZEN)) {
            throw new BankException("Could not freeze account " + accountId + ". Refresh its status and try again.");
        }

        List<String> warnings = new ArrayList<>();
        logAccountStatusChange(new ActivityLog(
                (long) session.getUserId(), Action.FREEZING, (long) accountId,
                null, Instant.now(), "Account frozen"), warnings);
        return List.copyOf(warnings);
    }

    // US-25: unfreeze after review.
    public List<String> unfreezeAccount(Session session, int accountId, String reason) {
        Account account = getAccount(session, accountId);
        String reviewOutcome = InputValidator.required(
                reason == null ? null : reason.strip(), "The outcome of the review");
        if (account.getStatus() != AccountStatus.FROZEN) {
            throw new ValidationException("Account " + accountId + " is not frozen.");
        }
        if (!accountDAO.updateAccountStatusIfCurrent(accountId, AccountStatus.FROZEN, AccountStatus.ACTIVE)) {
            throw new BankException("Could not unfreeze account " + accountId + ". Refresh its status and try again.");
        }

        int employeeId = session.getUserId();
        Instant occurredAt = Instant.now();
        List<String> warnings = new ArrayList<>();
        try {
            accountNoteService.createAccountNote(accountId, employeeId, reviewOutcome,
                    occurredAt, null, List.of("unfreeze"));
        } catch (NoteAuditException e) {
            warnings.add(e.getMessage());
        } catch (DataAccessException e) {
            warnings.add("Could not confirm the review note and its note-creation audit. "
                    + "Check the account notes before re-entering the note.");
        }

        logAccountStatusChange(new ActivityLog(
                (long) employeeId, Action.UNFREEZING, (long) accountId,
                null, occurredAt, "Account unfrozen after review: " + reviewOutcome), warnings);
        return List.copyOf(warnings);
    }

    private void logAccountStatusChange(ActivityLog log, List<String> warnings) {
        try {
            activityLogService.createActivityLog(log);
        } catch (DataAccessException e) {
            warnings.add("Could not confirm the account status activity log.");
        }
    }
}
