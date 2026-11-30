package com.revature.banking.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class ConnectionUtil {

    private static final String PROPERTIES_FILE = "src/main/resources/sqldb.properties";

    public static Connection getConnection() throws SQLException {
        try (FileInputStream file = new FileInputStream(PROPERTIES_FILE)) {
            Properties props = new Properties();
            props.load(file);
            String url = props.getProperty("CONNECTION_URL");
            String user = props.getProperty("CONNECTION_USERNAME");
            String pass = props.getProperty("CONNECTION_PASSWORD");
            return DriverManager.getConnection(url, user, pass);
        } catch (IOException e) {
            String url = System.getenv("CONN_URL");
            String user = System.getenv("CONN_NAME");
            String pass = System.getenv("CONN_PASS");
            if (url == null) {
                throw new SQLException("No database settings found. Create " + PROPERTIES_FILE
                        + " (see sqldb.properties.example) or set CONN_URL, CONN_NAME and CONN_PASS.");
            }
            return DriverManager.getConnection(url, user, pass);
        }
    }
}

