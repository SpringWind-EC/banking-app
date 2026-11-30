package com.revature.banking.service;

import com.revature.banking.dao.CustomerDAO;
import com.revature.banking.dao.EmployeeDAO;
import com.revature.banking.exception.AuthenticationException;
import com.revature.banking.exception.RecordNotFoundException;
import com.revature.banking.exception.ValidationException;
import com.revature.banking.model.Customer;
import com.revature.banking.model.Employee;
import com.revature.banking.security.PasswordHasher;

import java.time.LocalDateTime;

public class AuthService {

    private final CustomerDAO customerDAO;
    private final EmployeeDAO employeeDAO;

    public AuthService(CustomerDAO customerDAO, EmployeeDAO employeeDAO) {
        this.customerDAO = customerDAO;
        this.employeeDAO = employeeDAO;
    }

    // US-01, US-04: the password is stored only as a hash
    public void registerCustomer(String username, String password, String firstName, String lastName,
                                 String email, String phone, String address) {
        String cleanUsername = InputValidator.username(username);
        InputValidator.password(password);
        String cleanFirst = InputValidator.required(firstName, "First name");
        String cleanLast = InputValidator.required(lastName, "Last name");
        String cleanEmail = InputValidator.email(email);

        if (customerDAO.selectCustomerByUsername(cleanUsername) != null) {
            throw new ValidationException("That username is already taken.");
        }
        if (customerDAO.selectCustomerByEmail(cleanEmail) != null) {
            throw new ValidationException("An account with that email address already exists.");
        }

        Customer customer = new Customer(null, cleanUsername, PasswordHasher.hash(password), cleanFirst,
                cleanLast, cleanEmail, InputValidator.optional(phone), InputValidator.optional(address),
                LocalDateTime.now());
        customerDAO.insertCustomer(customer);
    }

    // US-02: the same message is used for an unknown username and a wrong password
    public Session loginCustomer(String username, String password) {
        Customer customer = customerDAO.selectCustomerByUsername(username);
        if (customer == null || !PasswordHasher.verify(password, customer.getPasswordHash())) {
            throw new AuthenticationException("Invalid username or password.");
        }
        return new Session(Role.CUSTOMER, customer.getCustomerId(), customer.getUsername(), customer.getFullName());
    }

    // US-19
    public Session loginEmployee(String username, String password) {
        Employee employee = employeeDAO.selectEmployeeByUsername(username);
        if (employee == null || !PasswordHasher.verify(password, employee.getPasswordHash())) {
            throw new AuthenticationException("Invalid username or password.");
        }
        return new Session(Role.EMPLOYEE, employee.getEmployeeId(), employee.getUsername(), employee.getFullName());
    }

    public Customer getProfile(Session session) {
        int customerId = session.requireCustomer();
        Customer customer = customerDAO.selectCustomerById(customerId);
        if (customer == null) {
            throw new RecordNotFoundException("Your customer record was not found.");
        }
        return customer;
    }

    
    // US-03: change name, email, phone or address. A null value means "keep the current value". The username cannot be changed.
     
    public void updateProfile(Session session, String firstName, String lastName, String email,
                              String phone, String address) {
        Customer customer = getProfile(session);

        if (firstName != null) {
            customer.setFirstName(InputValidator.required(firstName, "First name"));
        }
        if (lastName != null) {
            customer.setLastName(InputValidator.required(lastName, "Last name"));
        }
        if (email != null) {
            String cleanEmail = InputValidator.email(email);
            Customer other = customerDAO.selectCustomerByEmail(cleanEmail);
            if (other != null && !other.getCustomerId().equals(customer.getCustomerId())) {
                throw new ValidationException("Another account already uses that email address.");
            }
            customer.setEmail(cleanEmail);
        }
        if (phone != null) {
            customer.setPhone(InputValidator.optional(phone));
        }
        if (address != null) {
            customer.setAddress(InputValidator.optional(address));
        }
        customerDAO.updateCustomer(customer);
    }

    // US-04: the current password must be correct before it can be changed
    public void changePassword(Session session, String currentPassword, String newPassword) {
        Customer customer = getProfile(session);
        if (!PasswordHasher.verify(currentPassword, customer.getPasswordHash())) {
            throw new AuthenticationException("Your current password is incorrect.");
        }
        InputValidator.password(newPassword);
        customerDAO.updatePassword(customer.getCustomerId(), PasswordHasher.hash(newPassword));
    }
}
