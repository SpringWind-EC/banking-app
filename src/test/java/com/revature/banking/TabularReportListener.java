package com.revature.banking;

import org.junit.runner.Description;
import org.junit.runner.Result;
import org.junit.runner.notification.Failure;
import org.junit.runner.notification.RunListener;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Surefire run listener that prints every test result as a table at the end of the run and
 * saves the same table to target/test-report.txt.
 */
public class TabularReportListener extends RunListener {

    private static final class Row {
        String className;
        String scenario;
        String status = "PASS";
        String detail = "";
        long startNanos;
        long millis;
    }

    private final Map<String, Row> rows = new LinkedHashMap<>();

    private static Row newRow(Description description) {
        Row row = new Row();
        row.className = description.getTestClass() == null ? "?" : description.getTestClass().getSimpleName();
        row.scenario = humanize(description.getMethodName());
        return row;
    }

    @Override
    public void testStarted(Description description) {
        Row row = newRow(description);
        row.startNanos = System.nanoTime();
        rows.put(description.getDisplayName(), row);
    }

    @Override
    public void testFinished(Description description) {
        Row row = rows.get(description.getDisplayName());
        if (row != null) {
            row.millis = (System.nanoTime() - row.startNanos) / 1_000_000;
        }
    }

    @Override
    public void testFailure(Failure failure) {
        Row row = rows.get(failure.getDescription().getDisplayName());
        if (row != null) {
            row.status = failure.getException() instanceof AssertionError ? "FAIL" : "ERROR";
            String message = String.valueOf(failure.getException()).replaceAll("\\s+", " ");
            row.detail = message.length() > 90 ? message.substring(0, 87) + "..." : message;
        }
    }

    @Override
    public void testAssumptionFailure(Failure failure) {
        Row row = rows.get(failure.getDescription().getDisplayName());
        if (row != null) {
            row.status = "SKIP";
        }
    }

    @Override
    public void testIgnored(Description description) {
        Row row = newRow(description);
        row.status = "SKIP";
        rows.put(description.getDisplayName(), row);
    }

    @Override
    public void testRunFinished(Result result) {
        String report = render();
        System.out.println(report);
        try {
            Path target = Path.of("target");
            Files.createDirectories(target);
            Files.writeString(target.resolve("test-report.txt"), report);
        } catch (IOException e) {
            System.err.println("Could not write target/test-report.txt: " + e.getMessage());
        }
    }

    private String render() {
        List<String[]> detail = new ArrayList<>();
        Map<String, long[]> perClass = new LinkedHashMap<>();
        int index = 1;
        for (Row row : rows.values()) {
            detail.add(new String[] { String.valueOf(index++), row.className, row.scenario, row.status,
                    String.valueOf(row.millis), row.detail });
            long[] c = perClass.computeIfAbsent(row.className, k -> new long[5]);
            c[0]++;
            switch (row.status) {
                case "PASS" -> c[1]++;
                case "FAIL", "ERROR" -> c[2]++;
                default -> c[3]++;
            }
            c[4] += row.millis;
        }

        List<String[]> summary = new ArrayList<>();
        long[] total = new long[5];
        for (Map.Entry<String, long[]> e : perClass.entrySet()) {
            long[] c = e.getValue();
            summary.add(cells(e.getKey(), c));
            for (int i = 0; i < 5; i++) {
                total[i] += c[i];
            }
        }
        summary.add(cells("TOTAL", total));

        StringBuilder out = new StringBuilder("\nMONGODB ATLAS TEST REPORT\n");
        out.append(table(new String[] { "#", "Class", "Scenario / edge case", "Result", "ms", "Failure" }, detail));
        out.append("\nSUMMARY\n");
        out.append(table(new String[] { "Class", "Tests", "Passed", "Failed", "Skipped", "ms" }, summary));
        return out.toString();
    }

    private static String[] cells(String name, long[] c) {
        return new String[] { name, String.valueOf(c[0]), String.valueOf(c[1]), String.valueOf(c[2]),
                String.valueOf(c[3]), String.valueOf(c[4]) };
    }

    private static String table(String[] headers, List<String[]> body) {
        int[] widths = new int[headers.length];
        for (int i = 0; i < headers.length; i++) {
            widths[i] = headers[i].length();
        }
        for (String[] row : body) {
            for (int i = 0; i < row.length; i++) {
                widths[i] = Math.max(widths[i], row[i].length());
            }
        }
        StringBuilder sb = new StringBuilder();
        String rule = rule(widths);
        sb.append(rule).append(line(headers, widths)).append(rule);
        for (String[] row : body) {
            sb.append(line(row, widths));
        }
        return sb.append(rule).toString();
    }

    private static String rule(int[] widths) {
        StringBuilder sb = new StringBuilder("+");
        for (int w : widths) {
            sb.append("-".repeat(w + 2)).append('+');
        }
        return sb.append('\n').toString();
    }

    private static String line(String[] cells, int[] widths) {
        StringBuilder sb = new StringBuilder("|");
        for (int i = 0; i < cells.length; i++) {
            sb.append(' ').append(cells[i]).append(" ".repeat(widths[i] - cells[i].length())).append(" |");
        }
        return sb.append('\n').toString();
    }

    /** "returnsNotesNewestFirst" becomes "returns notes newest first". */
    private static String humanize(String methodName) {
        return methodName == null ? "" : methodName.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase();
    }
}
