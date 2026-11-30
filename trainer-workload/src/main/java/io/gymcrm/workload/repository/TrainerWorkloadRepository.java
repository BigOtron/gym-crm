package io.gymcrm.workload.repository;

import io.gymcrm.workload.model.TrainerWorkload;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/**
 * The trainers' training summaries in MongoDB (collection {@value TrainerWorkload#COLLECTION}).
 * <ul>
 *   <li>Search by username: {@link #findByTrainerUsername}, which uses the unique username index.</li>
 *   <li>Update by username: change the document found by username and {@code save} it. Thanks to its
 *       {@code @Version} field, the save replaces the document only if nobody changed it since it was read;
 *       otherwise it throws an {@code OptimisticLockingFailureException} and the message is retried.</li>
 *   <li>Search by name: {@link #findByTrainerFirstNameAndTrainerLastName}, which uses the name index.</li>
 * </ul>
 * Spring Data generates the queries from the method names.
 */
public interface TrainerWorkloadRepository extends MongoRepository<TrainerWorkload, String> {

    /** {@code { trainerUsername: ? }} */
    Optional<TrainerWorkload> findByTrainerUsername(String trainerUsername);

    /** {@code { trainerFirstName: ?, trainerLastName: ? }}: exact, case-sensitive match. */
    List<TrainerWorkload> findByTrainerFirstNameAndTrainerLastName(String trainerFirstName,
                                                                   String trainerLastName);
}
