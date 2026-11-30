package io.gymcrm.workload.model;

import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainerWorkloadTest {

    private static final YearMonth NOV_2026 = YearMonth.of(2026, 11);
    private static final YearMonth DEC_2026 = YearMonth.of(2026, 12);
    private static final YearMonth JAN_2027 = YearMonth.of(2027, 1);

    private final TrainerWorkload workload = new TrainerWorkload("Anna.Lee", "Anna", "Lee", true);

    /** year → (month → minutes), to compare in one assertion. */
    private static Map<Integer, Map<Integer, Integer>> summary(TrainerWorkload workload) {
        return workload.getYears().stream().collect(Collectors.toMap(WorkloadYear::getYear,
                year -> year.getMonths().stream().collect(Collectors.toMap(WorkloadMonth::getMonth,
                        WorkloadMonth::getTrainingsSummaryDuration))));
    }

    @Test
    void newTrainerHasNoYears() {
        assertEquals("Anna.Lee", workload.getTrainerUsername());
        assertEquals("Anna", workload.getTrainerFirstName());
        assertEquals("Lee", workload.getTrainerLastName());
        assertTrue(workload.getTrainerStatus());
        assertTrue(workload.getYears().isEmpty());
    }

    @Test
    void addsMinutesPerMonth() {
        workload.addMinutes(NOV_2026, 60);
        workload.addMinutes(NOV_2026, 45);
        workload.addMinutes(DEC_2026, 30);

        assertEquals(105, workload.minutesIn(NOV_2026));
        assertEquals(30, workload.minutesIn(DEC_2026));
        assertEquals(0, workload.minutesIn(JAN_2027));
        assertEquals(Map.of(2026, Map.of(11, 105, 12, 30)), summary(workload));
    }

    @Test
    void keepsYearsAndMonthsInAscendingOrder() {
        workload.addMinutes(JAN_2027, 10);
        workload.addMinutes(DEC_2026, 20);
        workload.addMinutes(NOV_2026, 30);

        assertEquals(List.of(2026, 2027), workload.getYears().stream().map(WorkloadYear::getYear).toList());
        assertEquals(List.of(11, 12), workload.getYears().get(0).getMonths().stream().map(WorkloadMonth::getMonth).toList());
    }

    @Test
    void removesMinutes() {
        workload.addMinutes(NOV_2026, 100);

        assertEquals(40, workload.removeMinutes(NOV_2026, 40));
        assertEquals(60, workload.minutesIn(NOV_2026));
    }

    @Test
    void neverRemovesMoreThanTheMonthHas() {
        workload.addMinutes(NOV_2026, 30);

        assertEquals(30, workload.removeMinutes(NOV_2026, 50));
        assertEquals(0, workload.minutesIn(NOV_2026));
    }

    @Test
    void removingFromAnUnknownMonthOrYearRemovesNothing() {
        workload.addMinutes(NOV_2026, 30);

        assertEquals(0, workload.removeMinutes(DEC_2026, 30));
        assertEquals(0, workload.removeMinutes(JAN_2027, 30));
        assertEquals(30, workload.minutesIn(NOV_2026));
    }

    @Test
    void dropsEmptyMonthsAndYears() {
        workload.addMinutes(NOV_2026, 30);
        workload.addMinutes(DEC_2026, 20);

        workload.removeMinutes(NOV_2026, 30);
        assertEquals(Map.of(2026, Map.of(12, 20)), summary(workload));

        workload.removeMinutes(DEC_2026, 20);
        assertTrue(workload.getYears().isEmpty());
    }

    @Test
    void rejectsNonPositiveMinutes() {
        assertThrows(IllegalArgumentException.class, () -> workload.addMinutes(NOV_2026, 0));
        assertThrows(IllegalArgumentException.class, () -> workload.removeMinutes(NOV_2026, -5));
    }

    @Test
    void rejectsATotalTooLargeForANumber() {
        workload.addMinutes(NOV_2026, Integer.MAX_VALUE);

        assertThrows(ArithmeticException.class, () -> workload.addMinutes(NOV_2026, 1));
    }

    @Test
    void updatesTrainerDetails() {
        workload.updateTrainer("Annie", "Leigh", false);

        assertEquals("Anna.Lee", workload.getTrainerUsername());
        assertEquals("Annie", workload.getTrainerFirstName());
        assertEquals("Leigh", workload.getTrainerLastName());
        assertFalse(workload.getTrainerStatus());
    }

    @Test
    void listsAreReadOnly() {
        workload.addMinutes(NOV_2026, 30);

        assertThrows(UnsupportedOperationException.class, () -> workload.getYears().clear());
        assertThrows(UnsupportedOperationException.class, () -> workload.getYears().get(0).getMonths().clear());
    }

    @Test
    void requiresUsername() {
        assertThrows(NullPointerException.class, () -> new TrainerWorkload(null, "Anna", "Lee", true));
    }
}
