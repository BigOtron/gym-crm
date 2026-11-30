package io.gymcrm.workload.repository;

import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoClient;
import io.gymcrm.workload.model.TrainerWorkload;
import io.gymcrm.workload.support.MongoTestContainer;
import jakarta.validation.ConstraintViolationException;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The repository, the indexes and both kinds of validation against a real MongoDB (Testcontainers).
 * Every test uses its own usernames, so the documents of other tests don't matter.
 */
@DataMongoTest
@ImportTestcontainers(MongoTestContainer.class)
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
@Import(WorkloadMongoConfig.class)
class TrainerWorkloadRepositoryTest {

    private static final YearMonth NOV_2026 = YearMonth.of(2026, 11);

    @Autowired
    private TrainerWorkloadRepository repository;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private MongoClient mongoClient;

    private final String username = "Trainer-" + UUID.randomUUID();

    private TrainerWorkload trainer(String username, String firstName, String lastName) {
        TrainerWorkload workload = new TrainerWorkload(username, firstName, lastName, true);
        workload.addMinutes(NOV_2026, 60);
        return workload;
    }

    private Document stored(String username) {
        return mongo.getCollection(TrainerWorkload.COLLECTION).find(new Document("trainerUsername", username)).first();
    }

    @Test
    void savesAndFindsByUsername() {
        repository.save(trainer(username, "Anna", "Lee"));

        TrainerWorkload found = repository.findByTrainerUsername(username).orElseThrow();

        assertNotNull(found.getId());
        assertEquals(0L, found.getVersion());
        assertEquals("Anna", found.getTrainerFirstName());
        assertEquals(60, found.minutesIn(NOV_2026));
        assertTrue(repository.findByTrainerUsername("Nobody-" + UUID.randomUUID()).isEmpty());
    }

    @Test
    void updatesTheDocumentFoundByUsername() {
        repository.save(trainer(username, "Anna", "Lee"));

        TrainerWorkload found = repository.findByTrainerUsername(username).orElseThrow();
        found.addMinutes(NOV_2026, 45);
        found.addMinutes(YearMonth.of(2027, 1), 30);
        repository.save(found);

        TrainerWorkload updated = repository.findByTrainerUsername(username).orElseThrow();
        assertEquals(found.getId(), updated.getId(), "the same document, not a second one");
        assertEquals(1L, updated.getVersion());
        assertEquals(105, updated.minutesIn(NOV_2026));
        assertEquals(30, updated.minutesIn(YearMonth.of(2027, 1)));
    }

    @Test
    void storesTheDocumentWithTheRequiredStructureAndTypes() {
        repository.save(trainer(username, "Anna", "Lee"));

        Document document = stored(username);

        assertEquals("Anna", document.getString("trainerFirstName"));
        assertEquals("Lee", document.getString("trainerLastName"));
        assertInstanceOf(Boolean.class, document.get("trainerStatus"), "the status is a boolean");
        Document year = document.getList("years", Document.class).get(0);
        assertEquals(2026, year.get("year"));
        Document month = year.getList("months", Document.class).get(0);
        assertEquals(11, month.get("month"));
        assertInstanceOf(Integer.class, month.get("trainingsSummaryDuration"), "the duration is a number");
        assertEquals(60, month.get("trainingsSummaryDuration"));
    }

    @Test
    void savingAnOutdatedCopyFails() {
        repository.save(trainer(username, "Anna", "Lee"));
        TrainerWorkload first = repository.findByTrainerUsername(username).orElseThrow();
        TrainerWorkload second = repository.findByTrainerUsername(username).orElseThrow();

        first.addMinutes(NOV_2026, 45);
        repository.save(first);
        second.addMinutes(NOV_2026, 30);

        assertThrows(OptimisticLockingFailureException.class, () -> repository.save(second));
        assertEquals(105, repository.findByTrainerUsername(username).orElseThrow().minutesIn(NOV_2026));
    }

    @Test
    void usernameIsUnique() {
        repository.save(trainer(username, "Anna", "Lee"));

        assertThrows(DuplicateKeyException.class, () -> repository.save(trainer(username, "Other", "Trainer")));
    }

    @Test
    void findsByFirstAndLastName() {
        String lastName = "Lee-" + UUID.randomUUID();
        repository.save(trainer(username, "Anna", lastName));
        repository.save(trainer(username + "1", "Anna", lastName));
        repository.save(trainer(username + "2", "David", lastName));

        List<TrainerWorkload> found = repository.findByTrainerFirstNameAndTrainerLastName("Anna", lastName);

        assertEquals(List.of(username, username + "1"),
                found.stream().map(TrainerWorkload::getTrainerUsername).sorted().toList());
        assertTrue(repository.findByTrainerFirstNameAndTrainerLastName("anna", lastName).isEmpty(),
                "exact match");
    }

    @Test
    void hasTheUsernameAndNameIndexes() {
        Map<String, IndexInfo> indexes = mongo.indexOps(TrainerWorkload.class).getIndexInfo().stream()
                .collect(Collectors.toMap(IndexInfo::getName, index -> index));

        IndexInfo byUsername = indexes.get(TrainerWorkload.USERNAME_INDEX);
        assertTrue(byUsername.isUnique());
        assertEquals(List.of("trainerUsername"), fields(byUsername));

        IndexInfo byName = indexes.get(TrainerWorkload.NAME_INDEX);
        assertFalse(byName.isUnique());
        assertEquals(List.of("trainerFirstName", "trainerLastName"), fields(byName));
    }

    private static List<String> fields(IndexInfo index) {
        return index.getIndexFields().stream().map(field -> field.getKey()).toList();
    }

    @Test
    void searchByNameUsesTheNameIndex() {
        Document plan = mongo.getCollection(TrainerWorkload.COLLECTION)
                .find(new Document("trainerFirstName", "Anna").append("trainerLastName", "Lee"))
                .explain();

        String winningPlan = plan.get("queryPlanner", Document.class).get("winningPlan", Document.class).toJson();
        assertTrue(winningPlan.contains("IXSCAN"), winningPlan);
        assertTrue(winningPlan.contains(TrainerWorkload.NAME_INDEX), winningPlan);
    }

    @Test
    void applicationRejectsAnInvalidDocumentBeforeSaving() {
        TrainerWorkload withoutName = new TrainerWorkload(username, " ", "Lee", true);

        ConstraintViolationException e = assertThrows(ConstraintViolationException.class,
                () -> repository.save(withoutName));

        assertEquals("trainerFirstName", e.getConstraintViolations().iterator().next().getPropertyPath().toString());
        assertTrue(repository.findByTrainerUsername(username).isEmpty());
    }

    @Test
    void mongoDbRejectsDocumentsThatDontMatchTheSchema() {
        Document valid = new Document("trainerUsername", username)
                .append("trainerFirstName", "Anna")
                .append("trainerLastName", "Lee")
                .append("trainerStatus", true)
                .append("years", List.of(new Document("year", 2026)
                        .append("months", List.of(new Document("month", 11).append("trainingsSummaryDuration", 60)))));
        List<Document> invalid = List.of(
                copy(valid).append("trainerStatus", "ACTIVE"),
                copyWithout(valid, "trainerLastName"),
                copy(valid).append("trainerFirstName", ""),
                copy(valid).append("years", List.of(new Document("year", 2026).append("months", List.of(
                        new Document("month", 13).append("trainingsSummaryDuration", 60))))),
                copy(valid).append("years", List.of(new Document("year", 2026).append("months", List.of(
                        new Document("month", 11).append("trainingsSummaryDuration", "sixty"))))),
                copy(valid).append("years", List.of(new Document("year", 2026).append("months", List.of()))));

        for (Document document : invalid) {
            MongoWriteException e = assertThrows(MongoWriteException.class,
                    () -> mongo.getCollection(TrainerWorkload.COLLECTION).insertOne(document), document.toJson());
            assertEquals(121, e.getCode(), "DocumentValidationFailure");
        }
        mongo.getCollection(TrainerWorkload.COLLECTION).insertOne(valid);
        assertEquals(60, repository.findByTrainerUsername(username).orElseThrow().minutesIn(NOV_2026));
    }

    private static Document copy(Document document) {
        return Document.parse(document.toJson());
    }

    private static Document copyWithout(Document document, String field) {
        Document copy = copy(document);
        copy.remove(field);
        return copy;
    }

    @Test
    void createsTheCollectionWithItsValidatorWhenItDoesNotExistYet() {
        // A database of its own, so the shared collection of the other tests stays as it is.
        MongoTemplate empty = new MongoTemplate(mongoClient, "schema-test-" + UUID.randomUUID());
        try {
            WorkloadMongoConfig.applySchema(empty);

            assertEquals(validator(mongo), validator(empty));
            assertTrue(validator(empty).contains("$jsonSchema"));
        } finally {
            empty.getDb().drop();
        }
    }

    /** The collection's validator, as MongoDB reports it. */
    private static String validator(MongoTemplate template) {
        Document info = template.getDb().listCollections()
                .filter(new Document("name", TrainerWorkload.COLLECTION)).first();
        assertNotNull(info, "no collection " + TrainerWorkload.COLLECTION);
        return info.get("options", Document.class).get("validator", Document.class).toJson();
    }
}
