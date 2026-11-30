package io.gymcrm.workload.repository;

import io.gymcrm.workload.model.TrainerWorkload;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.mongodb.core.CollectionOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.mapping.event.ValidatingEntityCallback;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class WorkloadMongoConfig {

    static final String SCHEMA = "mongo/trainer_workloads.schema.json";

    @Bean
    public ValidatingEntityCallback validatingEntityCallback(Validator validator) {
        return new ValidatingEntityCallback(validator);
    }

    /**
     * Runs once all beans exist, before the queue listener starts, so the validator is in place before the
     * first message is processed. Start-up fails if MongoDB can't be reached.
     */
    @Bean
    public SmartInitializingSingleton trainerWorkloadSchema(MongoTemplate mongo) {
        return () -> applySchema(mongo);
    }

    static void applySchema(MongoTemplate mongo) {
        Document validator = new Document("$jsonSchema", Document.parse(readSchema()));
        String collection = TrainerWorkload.COLLECTION;
        if (mongo.collectionExists(collection)) {
            // Already created (e.g. by the index creation): replace its validator with the current one.
            mongo.executeCommand(new Document("collMod", collection)
                    .append("validator", validator)
                    .append("validationLevel", "strict")
                    .append("validationAction", "error"));
            log.info("Updated the schema validator of collection {}", collection);
        } else {
            mongo.createCollection(collection, CollectionOptions.empty()
                    .validator(org.springframework.data.mongodb.core.validation.Validator.document(validator))
                    .strictValidation()
                    .failOnValidationError());
            log.info("Created collection {} with its schema validator", collection);
        }
    }

    private static String readSchema() {
        try {
            return new ClassPathResource(SCHEMA).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + SCHEMA, e);
        }
    }
}
