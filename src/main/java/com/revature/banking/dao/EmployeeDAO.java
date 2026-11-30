package com.revature.banking.dao;


import com.revature.banking.model.Employee;

public interface EmployeeDAO {
    public Employee selectEmployeeById(int employeeId);
    public Employee selectEmployeeByUsername(String username);
}