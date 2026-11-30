package io.gymcrm.workload.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

/** One month of a trainer's training summary. Part of {@link WorkloadYear}. */
public class WorkloadMonth {

    @Min(1)
    @Max(12)
    private int month;

    /** The month's total training minutes. A month that drops to 0 is removed, so it's always positive. */
    @Positive
    private int trainingsSummaryDuration;

    /** For Spring Data. */
    protected WorkloadMonth() {
    }

    WorkloadMonth(int month) {
        this.month = month;
    }

    void add(int minutes) {
        trainingsSummaryDuration = Math.addExact(trainingsSummaryDuration, minutes);
    }

    /** @return how many minutes were removed: at most what the month has */
    int remove(int minutes) {
        int removed = Math.min(trainingsSummaryDuration, minutes);
        trainingsSummaryDuration -= removed;
        return removed;
    }

    public int getMonth() {
        return month;
    }

    public int getTrainingsSummaryDuration() {
        return trainingsSummaryDuration;
    }
}
