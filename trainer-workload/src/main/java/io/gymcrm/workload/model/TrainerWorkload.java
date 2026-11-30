package io.gymcrm.workload.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A trainer's training summary: one MongoDB document per trainer, with the training minutes grouped by
 * year and then by month, both in ascending order.
 * <pre>
 * { "_id": ObjectId("..."), "trainerUsername": "Anna.Lee", "trainerFirstName": "Anna",
 *   "trainerLastName": "Lee", "trainerStatus": true,
 *   "years": [ { "year": 2026, "months": [ { "month": 11, "trainingsSummaryDuration": 105 } ] } ],
 *   "version": 3 }
 * </pre>
 * Indexes: {@code trainerUsername} (unique: the document is found and updated by it) and
 * {@code trainerFirstName + trainerLastName} (search by name). The collection also has a {@code $jsonSchema}
 * validator (see WorkloadMongoConfig), and the Bean Validation annotations here are checked before each save.
 */
@Document(collection = TrainerWorkload.COLLECTION)
@CompoundIndex(name = TrainerWorkload.NAME_INDEX, def = "{'trainerFirstName': 1, 'trainerLastName': 1}")
public class TrainerWorkload {

    public static final String COLLECTION = "trainer_workloads";
    public static final String USERNAME_INDEX = "trainerUsername_unique";
    public static final String NAME_INDEX = "trainerFirstName_trainerLastName";

    @Id
    private String id;

    /** Optimistic locking: saving a document that someone else changed in the meantime fails. */
    @Version
    private Long version;

    @NotBlank
    @Indexed(name = USERNAME_INDEX, unique = true)
    private String trainerUsername;

    @NotBlank
    private String trainerFirstName;

    @NotBlank
    private String trainerLastName;

    /** {@code true}: active. */
    @NotNull
    private Boolean trainerStatus;

    @NotNull
    @Valid
    private List<WorkloadYear> years = new ArrayList<>();

    /** For Spring Data, which fills the fields when it reads a document. */
    protected TrainerWorkload() {
    }

    public TrainerWorkload(String trainerUsername, String trainerFirstName, String trainerLastName,
                           boolean trainerStatus) {
        this.trainerUsername = Objects.requireNonNull(trainerUsername, "trainerUsername must not be null");
        updateTrainer(trainerFirstName, trainerLastName, trainerStatus);
    }

    /** The latest event always carries the trainer's current name and status. */
    public final void updateTrainer(String firstName, String lastName, boolean status) {
        this.trainerFirstName = firstName;
        this.trainerLastName = lastName;
        this.trainerStatus = status;
    }

    /** Adds the minutes to the month, creating the year and the month if needed. */
    public void addMinutes(YearMonth month, int minutes) {
        requirePositive(minutes);
        WorkloadYear year = findYear(month.getYear()).orElseGet(() -> insertYear(month.getYear()));
        year.addMinutes(month.getMonthValue(), minutes);
    }

    /**
     * Removes up to {@code minutes} from the month and returns how many were actually removed: never more
     * than the month has, so the total can't become negative. Empty months and years are dropped.
     */
    public int removeMinutes(YearMonth month, int minutes) {
        requirePositive(minutes);
        Optional<WorkloadYear> year = findYear(month.getYear());
        if (year.isEmpty()) {
            return 0;
        }
        int removed = year.get().removeMinutes(month.getMonthValue(), minutes);
        if (year.get().getMonths().isEmpty()) {
            years.remove(year.get());
        }
        return removed;
    }

    public int minutesIn(YearMonth month) {
        return findYear(month.getYear()).map(year -> year.minutesIn(month.getMonthValue())).orElse(0);
    }

    private Optional<WorkloadYear> findYear(int year) {
        return years.stream().filter(entry -> entry.getYear() == year).findFirst();
    }

    /** Keeps the list in ascending order. */
    private WorkloadYear insertYear(int year) {
        WorkloadYear created = new WorkloadYear(year);
        int position = 0;
        while (position < years.size() && years.get(position).getYear() < year) {
            position++;
        }
        years.add(position, created);
        return created;
    }

    static void requirePositive(int minutes) {
        if (minutes <= 0) {
            throw new IllegalArgumentException("Training duration must be positive");
        }
    }

    public String getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public String getTrainerUsername() {
        return trainerUsername;
    }

    public String getTrainerFirstName() {
        return trainerFirstName;
    }

    public String getTrainerLastName() {
        return trainerLastName;
    }

    public Boolean getTrainerStatus() {
        return trainerStatus;
    }

    /** The years in ascending order, read-only. */
    public List<WorkloadYear> getYears() {
        return Collections.unmodifiableList(years);
    }
}
