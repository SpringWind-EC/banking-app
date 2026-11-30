package com.revature.banking.presentation;

import java.util.Scanner;

public class EmployeeMenu {
    public int readChoice(Scanner scanner) {
        System.out.println("""
                Employee Menu
                1. Add account note
                2. Search account notes
                3. Flag suspicious activity
                4. List accounts with open flags
                5. View activity logs
                0. Exit
                """);

        while (true) {
            System.out.print("Choose an action (0-5) > ");
            if (!scanner.hasNextLine()) {
                return 0;
            }

            String choice = scanner.nextLine().strip();
            switch (choice) {
                case "0", "1", "2", "3", "4", "5" -> {
                    return Integer.parseInt(choice);
                }
                default -> System.out.println("Enter a number from 0 to 5.");
            }
        }
    }
}
