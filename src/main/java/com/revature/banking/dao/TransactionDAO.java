package com.revature.banking.dao;

import com.revature.banking.model.Transaction;
import com.revature.banking.model.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface TransactionDAO {
    public boolean deposit(int accountId, BigDecimal amount, String description, Integer employeeId);

    public boolean withdraw(int accountId, BigDecimal amount, String description, Integer employeeId);

    public boolean transfer(int fromAccountId, int toAccountId, BigDecimal amount, String description);

    public Transaction wireTransfer(int fromAccountId, int toAccountId, BigDecimal amount,
            String description, int employeeId);

    public Transaction selectTransactionById(long transactionId);

    public Transaction selectLatestTransaction(int accountId);

    public List<Transaction> selectTransactionsByAccountId(int accountId);

    public List<Transaction> selectTransactionsByType(int accountId, TransactionType type);

    public List<Transaction> selectTransactionsBetween(int accountId, LocalDateTime from, LocalDateTime to);
}
