package com.revature.banking;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JUnit Platform listener that prints every test result as a table at the end of the run and
 * saves the same table to target/test-report.txt.
 */
public class TabularReportListener implements TestExecutionListener {

    private static final class Row {
        String className;
        String scenario;
        String status = "PASS";
        String detail = "";
        long startNanos;
        long millis;
    }

    private final Map<String, Row> rows = new LinkedHashMap<>();
    private TestPlan testPlan;

    private static Row newRow(TestIdentifier test) {
        Row row = new Row();
        row.className = "?";
        row.scenario = test.getDisplayName();
        if (test.getSource().orElse(null) instanceof MethodSource method) {
            row.className = simpleName(method.getClassName());
            if (row.scenario.equals(method.getMethodName() + "()")) {
                row.scenario = humanize(method.getMethodName());
            }
        } else if (test.getSource().orElse(null) instanceof ClassSource testClass) {
            row.className = simpleName(testClass.getClassName());
            row.scenario = "class setup or cleanup";
        }
        return row;
    }

    @Override
    public synchronized void testPlanExecutionStarted(TestPlan plan) {
        testPlan = plan;
        rows.clear();
    }

    @Override
    public synchronized void executionStarted(TestIdentifier test) {
        if (test.isTest()) {
            Row row = newRow(test);
            row.startNanos = System.nanoTime();
            rows.put(test.getUniqueId(), row);
        }
    }

    @Override
    public synchronized void executionFinished(TestIdentifier test, TestExecutionResult result) {
        if (!test.isTest() && result.getStatus() != TestExecutionResult.Status.FAILED) {
            return;
        }
        Row row = rows.computeIfAbsent(test.getUniqueId(), id -> newRow(test));
        if (row.startNanos != 0) {
            row.millis = (System.nanoTime() - row.startNanos) / 1_000_000;
        }
        if (result.getStatus() == TestExecutionResult.Status.ABORTED) {
            row.status = "SKIP";
        } else if (result.getStatus() == TestExecutionResult.Status.FAILED) {
            Throwable failure = result.getThrowable().orElse(null);
            row.status = failure instanceof AssertionError ? "FAIL" : "ERROR";
            if (failure != null) {
                String message = failure.toString().replaceAll("\\s+", " ");
                row.detail = message.length() > 90 ? message.substring(0, 87) + "..." : message;
            }
        }
    }

    @Override
    public synchronized void executionSkipped(TestIdentifier test, String reason) {
        if (test.isTest()) {
            recordSkipped(test);
        } else {
            testPlan.getDescendants(test).stream().filter(TestIdentifier::isTest).forEach(this::recordSkipped);
        }
    }

    private void recordSkipped(TestIdentifier test) {
        rows.computeIfAbsent(test.getUniqueId(), id -> newRow(test)).status = "SKIP";
    }

    @Override
    public synchronized void testPlanExecutionFinished(TestPlan plan) {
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

    private static String simpleName(String className) {
        return className.substring(className.lastIndexOf('.') + 1);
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
