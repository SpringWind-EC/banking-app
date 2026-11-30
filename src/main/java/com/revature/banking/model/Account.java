package com.revature.banking.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;


public class Account {
    private Integer accountId;
    private Integer customerId;
    private AccountType accountType;
    private BigDecimal balance;
    private AccountStatus status;
    private LocalDateTime openedAt;

    public Account() { }

    public Account(Integer accountId, Integer customerId, AccountType accountType, BigDecimal balance,
                   AccountStatus status, LocalDateTime openedAt) {
        this.accountId = accountId;
        this.customerId = customerId;
        this.accountType = accountType;
        this.balance = balance;
        this.status = status;
        this.openedAt = openedAt;
    }

    public Integer getAccountId() {
        return accountId;
    }
    public void setAccountId(Integer accountId) {
        this.accountId = accountId;
    }
    public Integer getCustomerId() {
        return customerId;
    }
    public void setCustomerId(Integer customerId) {
        this.customerId = customerId;
    }
    public AccountType getAccountType() {
        return accountType;
    }
    public void setAccountType(AccountType accountType) {
        this.accountType = accountType;
    }
    public BigDecimal getBalance() {
        return balance;
    }
    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }
    public AccountStatus getStatus() {
        return status;
    }
    public void setStatus(AccountStatus status) {
        this.status = status;
    }
    public LocalDateTime getOpenedAt() {
        return openedAt;
    }
    public void setOpenedAt(LocalDateTime openedAt) {
        this.openedAt = openedAt;
    }

    @Override
    public String toString() {
        return "Account [accountId=" + accountId + ", customerId=" + customerId + ", accountType=" + accountType
                + ", balance=" + balance + ", status=" + status + "]";
    }
}
