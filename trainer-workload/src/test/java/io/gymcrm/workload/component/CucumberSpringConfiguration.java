package io.gymcrm.workload.component;

import io.cucumber.spring.CucumberContextConfiguration;
import io.gymcrm.workload.support.MongoTestContainer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * The application context shared by all scenarios: the whole service on a random port, its real MongoDB in
 * Docker and the in-memory broker of the test profile. Retries are fast, so failure scenarios don't wait.
 */
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "workload.messaging.redelivery-delay=10ms")
@ImportTestcontainers(MongoTestContainer.class)
@Import(ScenarioState.class)
public class CucumberSpringConfiguration {
}
