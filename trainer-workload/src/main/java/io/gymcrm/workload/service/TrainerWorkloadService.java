package io.gymcrm.workload.service;

import io.gymcrm.workload.model.TrainerWorkload;

import java.time.YearMonth;
import java.util.List;

public interface TrainerWorkloadService {

    /** Adds the training's minutes to its month, or removes them, depending on the action type. */
    void apply(WorkloadUpdate update);

    /** All years and months of the trainer. */
    TrainerWorkload getWorkload(String trainerUsername);

    /** The trainer's training minutes in one month (0 if none). */
    int getMinutes(String trainerUsername, YearMonth month);

    /** The training summaries of every trainer with this first and last name (exact match). */
    List<TrainerWorkload> findByName(String trainerFirstName, String trainerLastName);
}
