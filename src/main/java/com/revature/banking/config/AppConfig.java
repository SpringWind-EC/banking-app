package com.revature.banking.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class AppConfig {
    private static final Path MONGO_PROPERTIES = Path.of("mongodb-test.properties");

    public static String loadMongoUri() {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(MONGO_PROPERTIES)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + MONGO_PROPERTIES.toAbsolutePath(), e);
        }

        String uri = properties.getProperty("MONGODB_URI");
        if (uri == null || uri.isBlank()) {
            throw new IllegalStateException("Set MONGODB_URI in " + MONGO_PROPERTIES.toAbsolutePath());
        }
        return uri.strip();
    }
}
