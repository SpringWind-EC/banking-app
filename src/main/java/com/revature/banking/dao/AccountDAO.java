package com.revature.banking.dao;

import java.util.List;


import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;

public interface AccountDAO {
    public Account selectAccountById(int accountId);
    public List<Account> selectAllAccounts();
    public List<Account> selectAccountsByCustomerId(int customerId);
    public List<Account> selectAccountsByStatus(AccountStatus status);

    public boolean insertAccount(Account account);
    public boolean updateAccountStatus(int accountId, AccountStatus status);
    public boolean updateAccountStatusIfCurrent(int accountId, AccountStatus currentStatus, AccountStatus newStatus);
}
