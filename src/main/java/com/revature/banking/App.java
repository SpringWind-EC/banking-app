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
import com.revature.banking.presentation.ConsoleApp;
import com.revature.banking.presentation.ConsoleIO;
import com.revature.banking.service.AccountNoteService;
import com.revature.banking.service.AccountService;
import com.revature.banking.service.ActivityLogService;
import com.revature.banking.service.AuthService;
import com.revature.banking.service.EmployeeService;
import org.bson.Document;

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

            // PostgreSQL DAOs (connections come from ConnectionUtil)
            PostgresCustomerDAO customerDAO = new PostgresCustomerDAO();
            PostgresAccountDAO accountDAO = new PostgresAccountDAO();
            PostgresTransactionDAO transactionDAO = new PostgresTransactionDAO();
            AuthService authService = new AuthService(customerDAO, new PostgresEmployeeDAO());
            AccountService accountService = new AccountService(accountDAO, transactionDAO);
            EmployeeService employeeService = new EmployeeService(customerDAO, accountDAO,
                    transactionDAO, new AccountNoteService(noteDAO),
                    new ActivityLogService(activityLogDAO));
            new ConsoleApp(new ConsoleIO(scanner), authService, accountService, employeeService).run();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
