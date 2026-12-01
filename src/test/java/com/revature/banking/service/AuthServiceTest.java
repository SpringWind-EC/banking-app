package com.revature.banking.service;

import com.revature.banking.dao.CustomerDAO;
import com.revature.banking.dao.EmployeeDAO;
import com.revature.banking.exception.AccessDeniedException;
import com.revature.banking.exception.AuthenticationException;
import com.revature.banking.exception.ValidationException;
import com.revature.banking.model.Customer;
import com.revature.banking.model.Employee;
import com.revature.banking.security.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTest {

    // DAOs are mocked - no database is used
    @Mock
    private CustomerDAO customerDAO;

    @Mock
    private EmployeeDAO employeeDAO;

    private AuthService authService;

    // One real hash, reused by the tests (hashing is slow on purpose)
    private static final String ALICE_HASH = PasswordHasher.hash("Passw0rd1");

    @BeforeEach
    void setUp() {
        authService = new AuthService(customerDAO, employeeDAO);
    }

    private Customer alice() {
        return new Customer(1, "alice", ALICE_HASH, "Alice", "Nguyen", "alice@example.com",
                "555-0101", "12 Oak Street", LocalDateTime.now());
    }

    @Test
    @DisplayName("US-01: a valid registration saves the customer")
    void testRegisterSuccess() {
        authService.registerCustomer("carol", "Passw0rd1", "Carol", "Diaz", "carol@example.com", "", "");

        verify(customerDAO).insertCustomer(any(Customer.class));
    }

    @Test
    @DisplayName("US-01: a username that is already taken is rejected")
    void testRegisterDuplicateUsername() {
        when(customerDAO.selectCustomerByUsername("alice")).thenReturn(alice());

        ValidationException e = assertThrows(ValidationException.class, () ->
                authService.registerCustomer("alice", "Passw0rd1", "A", "B", "new@example.com", "", ""));

        assertEquals("That username is already taken.", e.getMessage());
        verify(customerDAO, never()).insertCustomer(any(Customer.class));
    }

    @Test
    @DisplayName("US-01: an email that is already used is rejected")
    void testRegisterDuplicateEmail() {
        when(customerDAO.selectCustomerByEmail("alice@example.com")).thenReturn(alice());

        assertThrows(ValidationException.class, () ->
                authService.registerCustomer("alice2", "Passw0rd1", "A", "B", "alice@example.com", "", ""));

        verify(customerDAO, never()).insertCustomer(any(Customer.class));
    }

    @Test
    @DisplayName("US-01: invalid registration input is rejected and nothing is saved")
    void testRegisterInvalidInput() {
        assertThrows(ValidationException.class, () ->
                authService.registerCustomer("al", "Passw0rd1", "A", "B", "a@example.com", "", ""));
        assertThrows(ValidationException.class, () ->
                authService.registerCustomer("carol", "short1", "A", "B", "a@example.com", "", ""));
        assertThrows(ValidationException.class, () ->
                authService.registerCustomer("carol", "Passw0rd1", "A", "B", "not-an-email", "", ""));

        verify(customerDAO, never()).insertCustomer(any(Customer.class));
    }

    @Test
    @DisplayName("US-02: correct username and password logs the customer in")
    void testCustomerLoginSuccess() {
        when(customerDAO.selectCustomerByUsername("alice")).thenReturn(alice());

        Session session = authService.loginCustomer("alice", "Passw0rd1");

        assertEquals(Role.CUSTOMER, session.getRole());
        assertEquals(1, session.getUserId());
    }

    @Test
    @DisplayName("US-02: a wrong password is rejected")
    void testCustomerLoginWrongPassword() {
        when(customerDAO.selectCustomerByUsername("alice")).thenReturn(alice());

        AuthenticationException e = assertThrows(AuthenticationException.class, () ->
                authService.loginCustomer("alice", "WrongPass9"));
        assertEquals("Invalid username or password.", e.getMessage());
    }

    @Test
    @DisplayName("US-02: an unknown username gets the same message as a wrong password")
    void testCustomerLoginUnknownUser() {
        AuthenticationException e = assertThrows(AuthenticationException.class, () ->
                authService.loginCustomer("ghost", "Passw0rd1"));
        assertEquals("Invalid username or password.", e.getMessage());
    }

    @Test
    @DisplayName("US-19: an employee can log in with employee credentials")
    void testEmployeeLogin() {
        Employee employee = new Employee(5, "jsmith", PasswordHasher.hash("Employee1"), "Jordan", "Smith",
                "jordan@bank.example", LocalDateTime.now());
        when(employeeDAO.selectEmployeeByUsername("jsmith")).thenReturn(employee);

        Session session = authService.loginEmployee("jsmith", "Employee1");

        assertEquals(Role.EMPLOYEE, session.getRole());
        assertEquals(5, session.getUserId());
    }

    @Test
    @DisplayName("US-21: a customer cannot log in through the employee login")
    void testCustomerCannotUseEmployeeLogin() {
        // alice is not in the employees table, so the employee DAO finds nothing
        assertThrows(AuthenticationException.class, () -> authService.loginEmployee("alice", "Passw0rd1"));
        verify(customerDAO, never()).selectCustomerByUsername(anyString());
    }

    @Test
    @DisplayName("US-03: an email used by another customer cannot be taken")
    void testUpdateProfileEmailTaken() {
        Customer bob = new Customer(2, "bob", "x", "Bob", "Okafor", "bob@example.com", null, null, LocalDateTime.now());
        when(customerDAO.selectCustomerById(1)).thenReturn(alice());
        when(customerDAO.selectCustomerByEmail("bob@example.com")).thenReturn(bob);
        Session session = new Session(Role.CUSTOMER, 1, "alice", "Alice Nguyen");

        assertThrows(ValidationException.class, () ->
                authService.updateProfile(session, null, null, "bob@example.com", null, null));
        verify(customerDAO, never()).updateCustomer(any(Customer.class));
    }

    @Test
    @DisplayName("US-03: an employee session cannot use the customer profile")
    void testEmployeeCannotUseCustomerProfile() {
        Session employee = new Session(Role.EMPLOYEE, 5, "jsmith", "Jordan Smith");
        assertThrows(AccessDeniedException.class, () -> authService.getProfile(employee));
    }

    @Test
    @DisplayName("US-04: the password is only changed when the current password is correct")
    void testChangePassword() {
        when(customerDAO.selectCustomerById(1)).thenReturn(alice());
        Session session = new Session(Role.CUSTOMER, 1, "alice", "Alice Nguyen");

        assertThrows(AuthenticationException.class, () ->
                authService.changePassword(session, "WrongPass9", "NewPass123"));
        verify(customerDAO, never()).updatePassword(eq(1), anyString());

        authService.changePassword(session, "Passw0rd1", "NewPass123");
        verify(customerDAO).updatePassword(eq(1), anyString());
    }
}
