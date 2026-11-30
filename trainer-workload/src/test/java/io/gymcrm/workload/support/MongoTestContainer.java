package io.gymcrm.workload.support;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * One real MongoDB in Docker for all Spring tests, started once per test run. Use it with
 * {@code @ImportTestcontainers(MongoTestContainer.class)}: {@code @ServiceConnection} points
 * spring.mongodb.uri at it. Tests use their own trainer usernames, so they don't see each other's data.
 */
public interface MongoTestContainer {

    @ServiceConnection
    MongoDBContainer MONGO = new MongoDBContainer("mongo:8.0");
}
