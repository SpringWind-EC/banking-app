package com.revature.banking.dao.postgres;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import com.revature.banking.config.ConnectionUtil;
import com.revature.banking.dao.AccountDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.Account;
import com.revature.banking.model.AccountStatus;
import com.revature.banking.model.AccountType;


public class PostgresAccountDAO implements AccountDAO {
    @Override
    public Account selectAccountById(int accountId) {
        String query = "SELECT * FROM bankapp.accounts WHERE account_id=?";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setInt(1, accountId);
            ResultSet rs = ps.executeQuery();

            Account account = null;
            while (rs.next()) {
                account = mapRow(rs);
            }
            return account;
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the account from the database.", e);
        }
    }

    @Override
    public List<Account> selectAllAccounts() {
        String query = "SELECT * FROM bankapp.accounts ORDER BY account_id";
        List<Account> accounts = new ArrayList<>();
        try (Connection conn = ConnectionUtil.getConnection();
                PreparedStatement ps = conn.prepareStatement(query);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                accounts.add(mapRow(rs));
            }
            return accounts;
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the accounts from the database.", e);
        }
    }

    @Override
    public List<Account> selectAccountsByCustomerId(int customerId) {
        String query = "SELECT * FROM bankapp.accounts WHERE customer_id=? ORDER BY account_id";
        List<Account> accounts = new ArrayList<>();

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setInt(1, customerId);
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                accounts.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the accounts from the database.", e);
        }
        return accounts;
    }

    @Override
    public List<Account> selectAccountsByStatus(AccountStatus status) {
        String query = "SELECT * FROM bankapp.accounts WHERE status=? ORDER BY account_id";
        List<Account> accounts = new ArrayList<>();

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setString(1, status.name());
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                accounts.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the accounts from the database.", e);
        }
        return accounts;
    }

    @Override
    public boolean insertAccount(Account account) {
        String query = "INSERT INTO bankapp.accounts VALUES(DEFAULT,?,?,?,?,?)";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setInt(1, account.getCustomerId());
            ps.setString(2, account.getAccountType().name());
            ps.setBigDecimal(3, account.getBalance());
            ps.setString(4, account.getStatus().name());
            ps.setTimestamp(5, Timestamp.valueOf(account.getOpenedAt()));

            int rowsAffected = ps.executeUpdate();
            return rowsAffected == 1;
        } catch (SQLException e) {
            throw new DataAccessException("Could not open the account.", e);
        }
    }

    @Override
    public boolean updateAccountStatus(int accountId, AccountStatus status) {
        String query = "UPDATE bankapp.accounts SET status=? WHERE account_id=?";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setString(1, status.name());
            ps.setInt(2, accountId);

            int rowsAffected = ps.executeUpdate();
            return rowsAffected == 1;
        } catch (SQLException e) {
            throw new DataAccessException("Could not change the account status.", e);
        }
    }

    @Override
    public boolean updateAccountStatusIfCurrent(int accountId, AccountStatus currentStatus, AccountStatus newStatus) {
        String query = "UPDATE bankapp.accounts SET status=? WHERE account_id=? AND status=?";

        try (Connection conn = ConnectionUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, newStatus.name());
            ps.setInt(2, accountId);
            ps.setString(3, currentStatus.name());
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DataAccessException("Could not change the account status.", e);
        }
    }

    private Account mapRow(ResultSet rs) throws SQLException {
        return new Account(
                rs.getInt("account_id"),
                rs.getInt("customer_id"),
                AccountType.valueOf(rs.getString("account_type")),
                rs.getBigDecimal("balance"),
                AccountStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("opened_at").toLocalDateTime()
        );
    }
}
