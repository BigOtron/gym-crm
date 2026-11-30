package io.gymcrm.workload.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** One year of a trainer's training summary: its months in ascending order. Part of {@link TrainerWorkload}. */
public class WorkloadYear {

    @Min(1)
    @Max(9999)
    private int year;

    /** A year without months is removed, so there is always at least one. */
    @NotEmpty
    @Valid
    private List<WorkloadMonth> months = new ArrayList<>();

    /** For Spring Data. */
    protected WorkloadYear() {
    }

    WorkloadYear(int year) {
        this.year = year;
    }

    void addMinutes(int month, int minutes) {
        findMonth(month).orElseGet(() -> insertMonth(month)).add(minutes);
    }

    /** @return how many minutes were removed (at most what the month has) */
    int removeMinutes(int month, int minutes) {
        Optional<WorkloadMonth> found = findMonth(month);
        if (found.isEmpty()) {
            return 0;
        }
        int removed = found.get().remove(minutes);
        if (found.get().getTrainingsSummaryDuration() == 0) {
            months.remove(found.get());
        }
        return removed;
    }

    int minutesIn(int month) {
        return findMonth(month).map(WorkloadMonth::getTrainingsSummaryDuration).orElse(0);
    }

    private Optional<WorkloadMonth> findMonth(int month) {
        return months.stream().filter(entry -> entry.getMonth() == month).findFirst();
    }

    /** Keeps the list in ascending order. */
    private WorkloadMonth insertMonth(int month) {
        WorkloadMonth created = new WorkloadMonth(month);
        int position = 0;
        while (position < months.size() && months.get(position).getMonth() < month) {
            position++;
        }
        months.add(position, created);
        return created;
    }

    public int getYear() {
        return year;
    }

    /** The months in ascending order, read-only. */
    public List<WorkloadMonth> getMonths() {
        return Collections.unmodifiableList(months);
    }
}
