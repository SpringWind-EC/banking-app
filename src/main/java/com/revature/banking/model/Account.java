package com.revature.banking.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public class Account {
    private Long id;
    private Long customerId;
    private AccountType type;
    private BigDecimal balance = BigDecimal.ZERO;
    private AccountStatus status = AccountStatus.ACTIVE;
    private Instant openedAt;
    private Instant closedAt;
    public Account() {
    }

    public Account(Long customerId, AccountType type) {
        this.customerId = customerId;
        this.type = type;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public AccountType getType() { return type; }
    public void setType(AccountType type) { this.type = type; }

    public BigDecimal getBalance() { return balance; }
    public void setBalance(BigDecimal balance) { this.balance = balance; }

    public AccountStatus getStatus() { return status; }
    public void setStatus(AccountStatus status) { this.status = status; }

    public Instant getOpenedAt() { return openedAt; }
    public void setOpenedAt(Instant openedAt) { this.openedAt = openedAt; }

    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }

    public boolean isActive() { return status == AccountStatus.ACTIVE; }
    public boolean isFrozen() { return status == AccountStatus.FROZEN; }
    public boolean isClosed() { return status == AccountStatus.CLOSED; }

    // checks if this account belongs to the given customer
    public boolean isOwnedBy(long customerId) {
        return this.customerId != null && this.customerId == customerId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Account other)) return false;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "Account{id=" + id + ", customerId=" + customerId + ", type=" + type
                + ", balance=" + balance + ", status=" + status + "}";
    }
}
