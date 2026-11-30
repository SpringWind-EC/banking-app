package com.revature.banking.dao.postgres;

import com.revature.banking.config.ConnectionUtil;
import com.revature.banking.dao.CustomerDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.Customer;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

public class PostgresCustomerDAO implements CustomerDAO {

    @Override
    public Customer selectFirstCustomer() {
        List<Customer> customers = selectFirstCustomers(1);
        return customers.isEmpty() ? null : customers.getFirst();
    }

    @Override
    public List<Customer> selectFirstCustomers(int limit) {
        String query = "SELECT * FROM bankapp.customers ORDER BY customer_id LIMIT ?";
        List<Customer> customers = new ArrayList<>();

        try (Connection conn = ConnectionUtil.getConnection();
                PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    customers.add(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load customers from the database.", e);
        }
        return customers;
    }

    @Override
    public Customer selectCustomerById(int customerId) {
        String query = "SELECT * FROM bankapp.customers WHERE customer_id=?";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setInt(1, customerId);
            ResultSet rs = ps.executeQuery();

            Customer customer = null;
            while (rs.next()) {
                customer = mapRow(rs);
            }
            return customer;
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the customer from the database.", e);
        }
    }

    @Override
    public Customer selectCustomerByUsername(String username) {
        String query = "SELECT * FROM bankapp.customers WHERE username=?";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setString(1, username);
            ResultSet rs = ps.executeQuery();

            Customer customer = null;
            while (rs.next()) {
                customer = mapRow(rs);
            }
            return customer;
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the customer from the database.", e);
        }
    }

    @Override
    public Customer selectCustomerByEmail(String email) {
        String query = "SELECT * FROM bankapp.customers WHERE LOWER(email)=LOWER(?)";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setString(1, email);
            ResultSet rs = ps.executeQuery();

            Customer customer = null;
            while (rs.next()) {
                customer = mapRow(rs);
            }
            return customer;
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the customer from the database.", e);
        }
    }

    @Override
    public List<Customer> searchCustomers(String searchText) {
        // Case-insensitive match on username, first name, last name, full name, or email.
        String query = "SELECT * FROM bankapp.customers "
                + "WHERE LOWER(username) LIKE ? OR LOWER(first_name) LIKE ? "
                + "OR LOWER(last_name) LIKE ? OR LOWER(email) LIKE ? "
                + "OR LOWER(first_name || ' ' || last_name) LIKE ? "
                + "ORDER BY last_name, first_name";
        String pattern = "%" + searchText.toLowerCase() + "%";
        List<Customer> customers = new ArrayList<>();

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setString(1, pattern);
            ps.setString(2, pattern);
            ps.setString(3, pattern);
            ps.setString(4, pattern);
            ps.setString(5, pattern);
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                customers.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not search customers.", e);
        }
        return customers;
    }

    @Override
    public boolean insertCustomer(Customer customer) {
        String query = "INSERT INTO bankapp.customers VALUES(DEFAULT,?,?,?,?,?,?,?,?)";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setString(1, customer.getUsername());
            ps.setString(2, customer.getPasswordHash());
            ps.setString(3, customer.getFirstName());
            ps.setString(4, customer.getLastName());
            ps.setString(5, customer.getEmail());
            ps.setString(6, customer.getPhone());
            ps.setString(7, customer.getAddress());
            ps.setTimestamp(8, Timestamp.valueOf(customer.getCreatedAt()));

            int rowsAffected = ps.executeUpdate();
            return rowsAffected == 1;
        } catch (SQLException e) {
            throw new DataAccessException("Could not save the new customer.", e);
        }
    }

    @Override
    public boolean updateCustomer(Customer customer) {

        String query = "UPDATE bankapp.customers SET first_name=?, last_name=?, email=?, phone=?, address=? "
                + "WHERE customer_id=?";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setString(1, customer.getFirstName());
            ps.setString(2, customer.getLastName());
            ps.setString(3, customer.getEmail());
            ps.setString(4, customer.getPhone());
            ps.setString(5, customer.getAddress());
            ps.setInt(6, customer.getCustomerId());

            int rowsAffected = ps.executeUpdate();
            return rowsAffected == 1;
        } catch (SQLException e) {
            throw new DataAccessException("Could not update the customer.", e);
        }
    }

    @Override
    public boolean updatePassword(int customerId, String passwordHash) {
        String query = "UPDATE bankapp.customers SET password_hash=? WHERE customer_id=?";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setString(1, passwordHash);
            ps.setInt(2, customerId);

            int rowsAffected = ps.executeUpdate();
            return rowsAffected == 1;
        } catch (SQLException e) {
            throw new DataAccessException("Could not change the password.", e);
        }
    }

    // builds a Customer from the current row of the ResultSet
    private Customer mapRow(ResultSet rs) throws SQLException {
        return new Customer(
                rs.getInt("customer_id"),
                rs.getString("username"),
                rs.getString("password_hash"),
                rs.getString("first_name"),
                rs.getString("last_name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getString("address"),
                rs.getTimestamp("created_at").toLocalDateTime());
    }
}
