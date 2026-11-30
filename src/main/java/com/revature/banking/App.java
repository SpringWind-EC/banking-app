package com.revature.banking;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.revature.banking.config.AppConfig;
import com.revature.banking.dao.mongo.MongoAccountNoteDAO;
import com.revature.banking.dao.mongo.MongoActivityLogDAO;
import com.revature.banking.presentation.AccountNoteAction;
import com.revature.banking.presentation.ConsoleIO;
import com.revature.banking.service.AccountNoteService;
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
            noteDAO.ensureIndexes();
            new MongoActivityLogDAO(database).ensureIndexes();

            AccountNoteAction noteAction = new AccountNoteAction(new AccountNoteService(noteDAO));
            runAccountNoteMenu(scanner, noteAction);
        }
    }

    //
    private static void runAccountNoteMenu(Scanner scanner, AccountNoteAction noteAction) {
        ConsoleIO io = new ConsoleIO(scanner);
        String[] options = { "Create account note", "Exit" };

        while (true) {
            int choice;
            try {
                choice = io.menu("Banking App", options);
            } catch (NoSuchElementException e) {
                return;
            }

            if (choice == 2) {
                return;
            }
            noteAction.addAccountNote(scanner);
        }
    }
}
