package com.revature.banking;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.revature.banking.config.AppConfig;
import com.revature.banking.dao.mongo.MongoAccountNoteDAO;
import com.revature.banking.dao.mongo.MongoActivityLogDAO;
import com.revature.banking.dao.postgres.PostgresAccountDAO;
import com.revature.banking.dao.postgres.PostgresCustomerDAO;
import com.revature.banking.dao.postgres.PostgresEmployeeDAO;
import com.revature.banking.dao.postgres.PostgresTransactionDAO;
import com.revature.banking.exception.BankException;
import com.revature.banking.presentation.ConsoleIO;
import com.revature.banking.presentation.EmployeeMenu;
import com.revature.banking.service.AccountNoteService;
import com.revature.banking.service.ActivityLogService;
import com.revature.banking.service.AuthService;
import com.revature.banking.service.EmployeeService;
import com.revature.banking.service.Session;
import org.bson.Document;

import java.util.NoSuchElementException;
import java.util.Scanner;

public class App {
    public static void main(String[] args) {
        String uri = AppConfig.loadMongoUri();

        try (MongoClient client = MongoClients.create(uri);
                Scanner scanner = new Scanner(System.in)) {
            MongoDatabase database = client.getDatabase("banking_app");
            database.runCommand(new Document("ping", 1));

            MongoAccountNoteDAO noteDAO = new MongoAccountNoteDAO(database);
            MongoActivityLogDAO activityLogDAO = new MongoActivityLogDAO(database);
            noteDAO.ensureIndexes();
            activityLogDAO.ensureIndexes();

            PostgresCustomerDAO customerDAO = new PostgresCustomerDAO();
            AuthService authService = new AuthService(customerDAO, new PostgresEmployeeDAO());
            EmployeeService employeeService = new EmployeeService(customerDAO, new PostgresAccountDAO(),
                    new PostgresTransactionDAO(), new AccountNoteService(noteDAO),
                    new ActivityLogService(activityLogDAO));
            runEmployeeLogin(new ConsoleIO(scanner), authService, employeeService);
        }
    }

    private static void runEmployeeLogin(ConsoleIO io, AuthService authService, EmployeeService employeeService) {
        String[] options = { "Employee login", "Exit" };

        while (true) {
            try {
                if (io.menu("Banking App", options) == 2) {
                    return;
                }
                String username = io.readRequired("Username: ");
                String password = io.readPassword("Password: ");
                Session session = authService.loginEmployee(username, password);
                new EmployeeMenu(io, employeeService, session).run();
            } catch (BankException e) {
                io.error(e.getMessage());
            } catch (NoSuchElementException e) {
                return;
            }
        }
    }
}
