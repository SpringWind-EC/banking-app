package com.revature.banking.presentation;

import com.revature.banking.exception.BankException;
import com.revature.banking.service.AccountService;
import com.revature.banking.service.AuthService;
import com.revature.banking.service.EmployeeService;
import com.revature.banking.service.Session;

import java.util.NoSuchElementException;

public class ConsoleApp {

    private final ConsoleIO io;
    private final AuthService authService;
    private final AccountService accountService;
    private final EmployeeService employeeService;

    public ConsoleApp(ConsoleIO io, AuthService authService, AccountService accountService,
            EmployeeService employeeService) {
        this.io = io;
        this.authService = authService;
        this.accountService = accountService;
        this.employeeService = employeeService;

    }

    public void run() {
        String[] options = { "Customer login", "Register as a new customer", "Employee login", "Exit" };
        System.out.println("Welcome to the Banking App!");

        while (true) {
            try {
                int choice = io.menu("Main menu", options);
                if (choice == 4) {
                    System.out.println("Goodbye!");
                    return;
                }
                switch (choice) {
                    case 1 -> customerLogin();
                    case 2 -> register();
                    case 3 -> employeeLogin();
                }
            } catch (NoSuchElementException e) {
                // the input ended (e.g. Ctrl+D) - close the app instead of crashing
                return;
            } catch (BankException e) {
                io.error(e.getMessage());
            }
            // catch (NoSuchElementException e) {
            // return;
            // }
        }
    }

    private void customerLogin() {
        String username = io.readRequired("Username: ");
        String password = io.readPassword("Password: ");
        Session session = authService.loginCustomer(username, password);
        new CustomerMenu(io, authService, accountService, session).run();
    }

    private void employeeLogin() {
        String username = io.readRequired("Employee username: ");
        String password = io.readPassword("Password: ");
        Session session = authService.loginEmployee(username, password);
        new EmployeeMenu(io, employeeService, session).run();
    }

    private void register() {
        System.out
                .println("Username: 3-50 letters, numbers or _.  Password: 8+ characters with a letter and a number.");
        String username = io.readRequired("Username: ");
        String firstName = io.readRequired("First name: ");
        String lastName = io.readRequired("Last name: ");
        String email = io.readRequired("Email: ");
        String phone = io.readLine("Phone (optional): ");
        String address = io.readLine("Address (optional): ");
        String password = io.readPassword("Password: ");
        String repeat = io.readPassword("Repeat password: ");
        if (!password.equals(repeat)) {
            io.error("The passwords don't match. Please register again.");
            return;
        }
        authService.registerCustomer(username, password, firstName, lastName, email, phone, address);
        io.success("Registration complete. You can now log in as " + username + ".");
    }
}
