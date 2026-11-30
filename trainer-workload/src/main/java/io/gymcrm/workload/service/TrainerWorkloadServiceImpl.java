package io.gymcrm.workload.service;

import io.gymcrm.workload.model.TrainerWorkload;
import io.gymcrm.workload.repository.TrainerWorkloadRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Processes the trainings Gym CRM reports. For each event:
 * <ol>
 *   <li>look up the trainer's document by username;</li>
 *   <li>none yet: create it, with the year and month of the training date and the training's duration;</li>
 *   <li>found: find the year and month of the training date (adding them if missing) and add the
 *       training's duration to the month's total (or subtract it for a deleted training);</li>
 *   <li>save the document.</li>
 * </ol>
 * Every log line carries the transaction id of the Gym CRM request that caused the event.
 */
@Slf4j
@Service
public class TrainerWorkloadServiceImpl implements TrainerWorkloadService {

    private final TrainerWorkloadRepository repository;

    public TrainerWorkloadServiceImpl(TrainerWorkloadRepository repository) {
        this.repository = repository;
    }

    @Override
    public void apply(WorkloadUpdate update) {
        Objects.requireNonNull(update, "update must not be null");
        YearMonth month = YearMonth.from(update.trainingDate());
        log.info("Processing {} of {} min for trainer {} in {}", update.actionType(),
                update.trainingDurationMinutes(), update.trainerUsername(), month);

        Optional<TrainerWorkload> found = find(update.trainerUsername());
        switch (update.actionType()) {
            case ADD -> add(update, month, found);
            case DELETE -> delete(update, month, found);
        }
    }

    private void add(WorkloadUpdate update, YearMonth month, Optional<TrainerWorkload> found) {
        TrainerWorkload workload = found.orElseGet(() -> {
            log.info("No training summary for trainer {} yet: creating it", update.trainerUsername());
            return new TrainerWorkload(update.trainerUsername(), update.trainerFirstName(),
                    update.trainerLastName(), update.active());
        });
        int before = workload.minutesIn(month);
        workload.updateTrainer(update.trainerFirstName(), update.trainerLastName(), update.active());
        workload.addMinutes(month, update.trainingDurationMinutes());

        TrainerWorkload saved = save(workload);
        log.info("Trainer {}, {}: {} + {} = {} min", update.trainerUsername(), month, before,
                update.trainingDurationMinutes(), saved.minutesIn(month));
    }

    private void delete(WorkloadUpdate update, YearMonth month, Optional<TrainerWorkload> found) {
        if (found.isEmpty()) {
            // The ADD never arrived here, so there is nothing to subtract from.
            log.warn("Nothing to delete: no training summary for trainer {}", update.trainerUsername());
            return;
        }
        TrainerWorkload workload = found.get();
        int before = workload.minutesIn(month);
        workload.updateTrainer(update.trainerFirstName(), update.trainerLastName(), update.active());
        int removed = workload.removeMinutes(month, update.trainingDurationMinutes());
        if (removed < update.trainingDurationMinutes()) {
            // The ADD for this training never arrived here (e.g. it was dead-lettered).
            log.warn("Trainer {} had only {} of {} min in {} to delete", update.trainerUsername(), before,
                    update.trainingDurationMinutes(), month);
        }

        TrainerWorkload saved = save(workload);
        log.info("Trainer {}, {}: {} - {} = {} min", update.trainerUsername(), month, before, removed,
                saved.minutesIn(month));
    }

    private Optional<TrainerWorkload> find(String trainerUsername) {
        Optional<TrainerWorkload> found = repository.findByTrainerUsername(trainerUsername);
        log.debug("Looked up the training summary of trainer {}: {}", trainerUsername,
                found.map(workload -> "found, version " + workload.getVersion()).orElse("not found"));
        return found;
    }

    private TrainerWorkload save(TrainerWorkload workload) {
        TrainerWorkload saved = repository.save(workload);
        log.debug("Saved the training summary of trainer {}, version {}", saved.getTrainerUsername(),
                saved.getVersion());
        return saved;
    }

    @Override
    public TrainerWorkload getWorkload(String trainerUsername) {
        return find(trainerUsername).orElseThrow(() -> {
            log.warn("No training summary found for trainer {}", trainerUsername);
            return new TrainerNotFoundException(trainerUsername);
        });
    }

    @Override
    public int getMinutes(String trainerUsername, YearMonth month) {
        return getWorkload(trainerUsername).minutesIn(month);
    }

    @Override
    public List<TrainerWorkload> findByName(String trainerFirstName, String trainerLastName) {
        List<TrainerWorkload> found = repository.findByTrainerFirstNameAndTrainerLastName(trainerFirstName,
                trainerLastName);
        log.debug("Found {} training summaries for trainer name {} {}", found.size(), trainerFirstName,
                trainerLastName);
        return found;
    }
}
