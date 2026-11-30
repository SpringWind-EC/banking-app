package com.revature.banking.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;


public class Transaction {
    private Integer transactionId;
    private Integer accountId;
    private TransactionType transactionType;
    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private Integer counterpartyAccountId;   
    private Integer initiatedByEmployeeId;   // null when the customer did it
    private String description;
    private LocalDateTime createdAt;

    public Transaction() { }

    public Transaction(Integer transactionId, Integer accountId, TransactionType transactionType,
                       BigDecimal amount, BigDecimal balanceAfter, Integer counterpartyAccountId,
                       Integer initiatedByEmployeeId, String description, LocalDateTime createdAt) {
        this.transactionId = transactionId;
        this.accountId = accountId;
        this.transactionType = transactionType;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.counterpartyAccountId = counterpartyAccountId;
        this.initiatedByEmployeeId = initiatedByEmployeeId;
        this.description = description;
        this.createdAt = createdAt;
    }

    public Integer getTransactionId() {
        return transactionId;
    }
    public void setTransactionId(Integer transactionId) {
        this.transactionId = transactionId;
    }
    public Integer getAccountId() {
        return accountId;
    }
    public void setAccountId(Integer accountId) {
        this.accountId = accountId;
    }
    public TransactionType getTransactionType() {
        return transactionType;
    }
    public void setTransactionType(TransactionType transactionType) {
        this.transactionType = transactionType;
    }
    public BigDecimal getAmount() {
        return amount;
    }
    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }
    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }
    public void setBalanceAfter(BigDecimal balanceAfter) {
        this.balanceAfter = balanceAfter;
    }
    public Integer getCounterpartyAccountId() {
        return counterpartyAccountId;
    }
    public void setCounterpartyAccountId(Integer counterpartyAccountId) {
        this.counterpartyAccountId = counterpartyAccountId;
    }
    public Integer getInitiatedByEmployeeId() {
        return initiatedByEmployeeId;
    }
    public void setInitiatedByEmployeeId(Integer initiatedByEmployeeId) {
        this.initiatedByEmployeeId = initiatedByEmployeeId;
    }
    public String getDescription() {
        return description;
    }
    public void setDescription(String description) {
        this.description = description;
    }
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return "Transaction [transactionId=" + transactionId + ", accountId=" + accountId
                + ", transactionType=" + transactionType + ", amount=" + amount
                + ", balanceAfter=" + balanceAfter + ", createdAt=" + createdAt + "]";
    }
}
