package com.revature.banking.dao.postgres;

import com.revature.banking.model.Customer;
import java.util.List;
import java.util.Optional;

public interface PostgresCustomerDAO {
    Customer create(Customer customer);

    Optional<Customer> findbyId(long customerId);
    Optional<Customer> findByUsername(String username);
    Optional<Customer> findByEmail(String email);

    List<Customer> search(String query);
    List<Customer> findAll();

    boolean update(Customer customer);
    boolean updatePassword(long customerId, String newPasswordHash); // returns false if there is the id does not exist

    boolean delete(long customerId); //deletes a customer who has no account
}
