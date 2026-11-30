package com.revature.banking;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.revature.banking.config.AppConfig;
import com.revature.banking.dao.mongo.MongoAccountNoteDAO;
import com.revature.banking.dao.mongo.MongoActivityLogDAO;
import com.revature.banking.presentation.AccountNoteAction;
import com.revature.banking.service.AccountNoteService;

import org.bson.Document;

public class App {
    public static void main(String[] args) {
        // Establish MongoDB connection
        String uri = AppConfig.loadMongoUri();

        try (MongoClient client = MongoClients.create(uri)) {
            MongoDatabase database = client.getDatabase("banking_app");
            database.runCommand(new Document("ping", 1));

            MongoAccountNoteDAO noteDAO = new MongoAccountNoteDAO(database);
            MongoActivityLogDAO activityLogDAO = new MongoActivityLogDAO(database);
            noteDAO.ensureIndexes();
            activityLogDAO.ensureIndexes();

            System.out.println("MongoDB is ready. Indexes are in place.");
        }
    }
}
