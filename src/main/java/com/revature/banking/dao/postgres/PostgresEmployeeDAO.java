package com.revature.banking.dao.postgres;

import com.revature.banking.config.ConnectionUtil;
import com.revature.banking.dao.EmployeeDAO;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.Employee;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class PostgresEmployeeDAO implements EmployeeDAO {

    @Override
    public Employee selectEmployeeById(int employeeId) {
        String query = "SELECT * FROM bankapp.employees WHERE employee_id=?";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setInt(1, employeeId);
            ResultSet rs = ps.executeQuery();

            Employee employee = null;
            while (rs.next()) {
                employee = mapRow(rs);
            }
            return employee;
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the employee from the database.", e);
        }
    }

    @Override
    public Employee selectEmployeeByUsername(String username) {
        String query = "SELECT * FROM bankapp.employees WHERE username=?";

        try (Connection conn = ConnectionUtil.getConnection()) {
            PreparedStatement ps = conn.prepareStatement(query);
            ps.setString(1, username);
            ResultSet rs = ps.executeQuery();

            Employee employee = null;
            while (rs.next()) {
                employee = mapRow(rs);
            }
            return employee;
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the employee from the database.", e);
        }
    }

    private Employee mapRow(ResultSet rs) throws SQLException {
        return new Employee(
                rs.getInt("employee_id"),
                rs.getString("username"),
                rs.getString("password_hash"),
                rs.getString("first_name"),
                rs.getString("last_name"),
                rs.getString("email"),
                rs.getTimestamp("created_at").toLocalDateTime()
        );
    }
}

