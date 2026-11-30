package com.revature.banking.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Scanner;

import org.junit.jupiter.api.Test;

public class ConsoleIOTest {
    @Test
    public void dateRangeRejectsInvalidDatesAndIncludesTheFullEndDay() {
        try (Scanner scanner = new Scanner("4\n02/30/2026\n11/01/2026\n10/31/2026\n11/01/2026\n")) {
            ConsoleIO.DateRange dates = new ConsoleIO(scanner).chooseDateRange();
            LocalDate day = LocalDate.of(2026, 11, 1);
            ZoneId zone = ZoneId.systemDefault();
            assertEquals(day.atStartOfDay(zone).toInstant(), dates.fromInclusive());
            assertEquals(day.plusDays(1).atStartOfDay(zone).toInstant(), dates.toExclusive());
        }
    }
}
