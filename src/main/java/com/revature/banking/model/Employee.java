package com.revature.banking.model;

import java.time.LocalDateTime;


public class Employee {
    private Integer employeeId;
    private String username;
    private String passwordHash;
    private String firstName;
    private String lastName;
    private String email;
    private LocalDateTime createdAt;

    public Employee() { }

    public Employee(Integer employeeId, String username, String passwordHash, String firstName,
                    String lastName, String email, LocalDateTime createdAt) {
        this.employeeId = employeeId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.createdAt = createdAt;
    }

    public Integer getEmployeeId() {
        return employeeId;
    }
    public void setEmployeeId(Integer employeeId) {
        this.employeeId = employeeId;
    }
    public String getUsername() {
        return username;
    }
    public void setUsername(String username) {
        this.username = username;
    }
    public String getPasswordHash() {
        return passwordHash;
    }
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }
    public String getFirstName() {
        return firstName;
    }
    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }
    public String getLastName() {
        return lastName;
    }
    public void setLastName(String lastName) {
        this.lastName = lastName;
    }
    public String getEmail() {
        return email;
    }
    public void setEmail(String email) {
        this.email = email;
    }
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    // the password hash is left out on purpose
    @Override
    public String toString() {
        return "Employee [employeeId=" + employeeId + ", username=" + username
                + ", name=" + getFullName() + "]";
    }
}
