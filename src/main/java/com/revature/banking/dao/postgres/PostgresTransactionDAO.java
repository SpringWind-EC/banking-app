package com.revature.banking.dao.postgres;

import com.revature.banking.config.ConnectionUtil;
import com.revature.banking.dao.TransactionDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.Transaction;
import com.revature.banking.model.TransactionType;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class PostgresTransactionDAO implements TransactionDAO {

    private static final String ADD_TO_BALANCE = "UPDATE bankapp.accounts SET balance = balance + ? WHERE account_id=? AND status <> 'CLOSED'";
    // money can only leave an active account that has enough money in it
    private static final String TAKE_FROM_BALANCE = "UPDATE bankapp.accounts SET balance = balance - ? WHERE account_id=? AND status='ACTIVE' AND balance >= ?";
    private static final String SELECT_BALANCE = "SELECT balance FROM bankapp.accounts WHERE account_id=?";
    private static final String INSERT_TRANSACTION = "INSERT INTO bankapp.transactions VALUES(DEFAULT,?,?,?,?,?,?,?,?) RETURNING *";

    @Override
    public boolean deposit(int accountId, BigDecimal amount, String description, Integer employeeId) {
        try (Connection conn = ConnectionUtil.getConnection()) {
            try {
                conn.setAutoCommit(false);

                if (addToBalance(conn, accountId, amount) == 0) {
                    conn.rollback();
                    return false;
                }
                BigDecimal newBalance = selectBalance(conn, accountId);
                insertTransaction(conn, accountId, TransactionType.DEPOSIT, amount, newBalance,
                        null, employeeId, description);

                conn.commit();
                return true;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new DataAccessException("The deposit failed. No money was moved.", e);
        }
    }

    @Override
    public boolean withdraw(int accountId, BigDecimal amount, String description, Integer employeeId) {
        try (Connection conn = ConnectionUtil.getConnection()) {
            try {
                conn.setAutoCommit(false);

                if (takeFromBalance(conn, accountId, amount) == 0) {
                    conn.rollback();
                    return false;
                }
                BigDecimal newBalance = selectBalance(conn, accountId);
                insertTransaction(conn, accountId, TransactionType.WITHDRAWAL, amount, newBalance,
                        null, employeeId, description);

                conn.commit();
                return true;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new DataAccessException("The withdrawal failed. No money was moved.", e);
        }
    }

    @Override
    public boolean transfer(int fromAccountId, int toAccountId, BigDecimal amount,
            String description) {
        return moveMoney(fromAccountId, toAccountId, amount, description, null,
                TransactionType.TRANSFER_OUT, TransactionType.TRANSFER_IN) != null;
    }

    @Override
    public Transaction wireTransfer(int fromAccountId, int toAccountId, BigDecimal amount,
            String description, int employeeId) {
        return moveMoney(fromAccountId, toAccountId, amount, description, employeeId,
                TransactionType.WIRE_OUT, TransactionType.WIRE_IN);
    }

    // Debit one account and credit the other as one transaction

    private Transaction moveMoney(int fromAccountId, int toAccountId, BigDecimal amount,
            String description, Integer employeeId,
            TransactionType outType, TransactionType inType) {
        try (Connection conn = ConnectionUtil.getConnection()) {
            conn.setAutoCommit(false);
            try {
                if (takeFromBalance(conn, fromAccountId, amount) == 0
                        || addToBalance(conn, toAccountId, amount) == 0) {
                    conn.rollback();
                    return null;
                }

                Transaction outgoing = insertTransaction(conn, fromAccountId, outType, amount,
                        selectBalance(conn, fromAccountId), toAccountId, employeeId, description);
                insertTransaction(conn, toAccountId, inType, amount,
                        selectBalance(conn, toAccountId), fromAccountId, employeeId, description);

                conn.commit();
                return outgoing;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Could not confirm the transfer outcome. Check transaction history before retrying.", e);
        }
    }

    @Override
    public Transaction selectTransactionById(long transactionId) {
        String query = "SELECT * FROM bankapp.transactions WHERE transaction_id=?";

        try (Connection conn = ConnectionUtil.getConnection();
                PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setLong(1, transactionId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the transaction.", e);
        }
    }

    @Override
    public Transaction selectLatestTransaction(int accountId) {
        // the first row is the latest transaction
        String query = "SELECT * FROM bankapp.transactions WHERE account_id=? ORDER BY transaction_id DESC";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setInt(1, accountId);
            ResultSet rs = ps.executeQuery();

            if (rs.next()) {
                return mapRow(rs);
            }
            return null;
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the transaction.", e);
        }
    }

    @Override
    public List<Transaction> selectTransactionsByAccountId(int accountId) {
        String query = "SELECT * FROM bankapp.transactions WHERE account_id=? "
                + "ORDER BY created_at DESC, transaction_id DESC";
        List<Transaction> transactions = new ArrayList<>();

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setInt(1, accountId);
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                transactions.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the transaction history.", e);
        }
        return transactions;
    }

    @Override
    public List<Transaction> selectTransactionsByType(int accountId, TransactionType type) {
        String query = "SELECT * FROM bankapp.transactions WHERE account_id=? AND transaction_type=? "
                + "ORDER BY created_at DESC, transaction_id DESC";
        List<Transaction> transactions = new ArrayList<>();

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setInt(1, accountId);
            ps.setString(2, type.name());
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                transactions.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the transaction history.", e);
        }
        return transactions;
    }

    @Override
    public List<Transaction> selectTransactionsBetween(int accountId, LocalDateTime from, LocalDateTime to) {
        String query = "SELECT * FROM bankapp.transactions WHERE account_id=? AND created_at BETWEEN ? AND ? "
                + "ORDER BY created_at DESC, transaction_id DESC";
        List<Transaction> transactions = new ArrayList<>();

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setInt(1, accountId);
            ps.setTimestamp(2, Timestamp.valueOf(from));
            ps.setTimestamp(3, Timestamp.valueOf(to));
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                transactions.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the transaction history.", e);
        }
        return transactions;
    }

    // helpers used inside one transaction (they share the same Connection)

    private int addToBalance(Connection conn, int accountId, BigDecimal amount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(ADD_TO_BALANCE)) {
            ps.setBigDecimal(1, amount);
            ps.setInt(2, accountId);
            return ps.executeUpdate();
        }
    }

    private int takeFromBalance(Connection conn, int accountId, BigDecimal amount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(TAKE_FROM_BALANCE)) {
            ps.setBigDecimal(1, amount);
            ps.setInt(2, accountId);
            ps.setBigDecimal(3, amount);
            return ps.executeUpdate();
        }
    }

    private BigDecimal selectBalance(Connection conn, int accountId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT_BALANCE)) {
            ps.setInt(1, accountId);
            ResultSet rs = ps.executeQuery();
            rs.next();
            return rs.getBigDecimal("balance");
        }
    }

    private Transaction insertTransaction(Connection conn, int accountId, TransactionType type, BigDecimal amount,
            BigDecimal balanceAfter, Integer counterpartyAccountId,
            Integer employeeId, String description) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_TRANSACTION)) {
            ps.setInt(1, accountId);
            ps.setString(2, type.name());
            ps.setBigDecimal(3, amount);
            ps.setBigDecimal(4, balanceAfter);
            if (counterpartyAccountId == null) {
                ps.setNull(5, Types.INTEGER);
            } else {
                ps.setInt(5, counterpartyAccountId);
            }
            if (employeeId == null) {
                ps.setNull(6, Types.INTEGER);
            } else {
                ps.setInt(6, employeeId);
            }
            ps.setString(7, description);
            ps.setTimestamp(8, Timestamp.valueOf(LocalDateTime.now()));
            try (ResultSet inserted = ps.executeQuery()) {
                if (!inserted.next()) {
                    throw new SQLException("Transaction insert returned no row.");
                }
                return mapRow(inserted);
            }
        }
    }

    private Transaction mapRow(ResultSet rs) throws SQLException {
        // getInt returns 0 for NULL, so wasNull() tells us the column was really empty
        Integer counterparty = rs.getInt("counterparty_account_id");
        if (rs.wasNull()) {
            counterparty = null;
        }
        Integer employeeId = rs.getInt("initiated_by_employee_id");
        if (rs.wasNull()) {
            employeeId = null;
        }
        return new Transaction(
                rs.getInt("transaction_id"),
                rs.getInt("account_id"),
                TransactionType.valueOf(rs.getString("transaction_type")),
                rs.getBigDecimal("amount"),
                rs.getBigDecimal("balance_after"),
                counterparty,
                employeeId,
                rs.getString("description"),
                rs.getTimestamp("created_at").toLocalDateTime());
    }
}
