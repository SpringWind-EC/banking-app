package com.revature.banking.dao;

import java.util.List;
import java.util.Optional;

import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;

public interface AccountDAO {
    Account create(Account account);
    Optional<Account> findById(long accountId);

    //all customer accounts from oldest to youngest - including closed ones
    List<Account> findByCustomerId(long customerId);

    // all accounts with a given status
    List<Account> findByStatus(AccountStatus status);

    // chnages the status 
    boolean updateStatus(long accountId, AccountStatus newStatus);
}
