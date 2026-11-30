package com.revature.banking.presentation;

import com.revature.banking.model.Account;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;
import com.revature.banking.model.LogSearch;
import com.revature.banking.service.EmployeeService;
import com.revature.banking.service.Session;

import java.util.List;

public class ActivityLogAction {
    private final EmployeeService employeeService;
    private final AccountPicker accountPicker;

    public ActivityLogAction(EmployeeService employeeService) {
        this.employeeService = employeeService;
        this.accountPicker = new AccountPicker(employeeService);
    }

    public void viewActivityLogs(ConsoleIO io, Session session) {
        int scope = io.menu("Activity logs", new String[] { "Choose an account", "All activity logs", "Cancel" });
        if (scope == 3) {
            return;
        }
        Long accountId = null;
        if (scope == 1) {
            Account account = accountPicker.chooseAccount(io, session);
            if (account == null) {
                return;
            }
            accountId = account.getAccountId().longValue();
        }

        List<ActivityLog> logs = employeeService.searchActivityLogs(session,
                new LogSearch(null, null, null, null, accountId, null));
        if (logs.isEmpty()) {
            printLogs(logs);
            return;
        }

        int choice = io.menu("Show activity logs", new String[] { "Show all in this scope", "Filter logs", "Cancel" });
        switch (choice) {
            case 1 -> printLogs(logs);
            case 2 -> printLogs(filterLogs(io, session, accountId, logs));
        }
    }

    private List<ActivityLog> filterLogs(ConsoleIO io, Session session, Long accountId, List<ActivityLog> logs) {
        Long employeeId = io.chooseEmployeeFilter("Filter by employee", logs.stream().map(ActivityLog::getEmployeeId).toList());
        List<Action> actions = logs.stream().map(ActivityLog::getActionType).distinct().sorted().toList();
        Action action = io.chooseFilter("Filter by action", "Any action", actions, ActivityLogAction::actionLabel);
        ConsoleIO.DateRange dates = io.chooseDateRange();
        return employeeService.searchActivityLogs(session,
                new LogSearch(employeeId, action, dates.fromInclusive(), dates.toExclusive(), accountId, null));
    }

    private void printLogs(List<ActivityLog> logs) {
        if (logs.isEmpty()) {
            System.out.println("  No activity logs found.");
            return;
        }
        for (ActivityLog log : logs) {
            String account = log.getAccountId() == null ? "" : " | Account #" + log.getAccountId();
            String customer = log.getCustomerId() == null ? "" : " | Customer #" + log.getCustomerId();
            System.out.printf("  %s | Employee #%d | %s%s%s%n", ConsoleIO.formatTimestamp(log.getOccurredAt()),
                    log.getEmployeeId(), actionLabel(log.getActionType()), account, customer);
            log.getDetails().lines().forEach(line -> System.out.println("    " + line));
        }
    }

    private static String actionLabel(Action action) {
        return switch (action) {
            case WIRE_TRANSFERS -> "Wire transfer";
            case FREEZING -> "Account frozen";
            case UNFREEZING -> "Account unfrozen";
            case CREATING_NOTES -> "Note created";
            case VIEWING_CUSTOMER_ACCOUNTS -> "Customer accounts viewed";
        };
    }

}
