package com.revature.banking.dao;

import java.util.List;

import com.revature.banking.model.Customer;

public interface CustomerDAO {
    public Customer selectFirstCustomer();

    public List<Customer> selectFirstCustomers(int limit);

    public Customer selectCustomerById(int customerId);

    public Customer selectCustomerByUsername(String username);

    public Customer selectCustomerByEmail(String email);

    public List<Customer> searchCustomers(String searchText);

    public boolean insertCustomer(Customer customer);

    public boolean updateCustomer(Customer customer);

    public boolean updatePassword(int customerId, String passwordHash);
}
