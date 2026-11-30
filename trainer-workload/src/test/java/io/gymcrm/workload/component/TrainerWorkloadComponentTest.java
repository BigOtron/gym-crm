package io.gymcrm.workload.component;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

/**
 * Component tests of the Trainer Workload service, written as Cucumber features (src/test/resources/features).
 * The whole service runs on a random port with a real MongoDB (Testcontainers) and an in-memory broker; the
 * steps play Gym CRM: they put messages on the queue and call the REST API with service tokens.
 * <p>
 * Run with the other tests ({@code ./gradlew test}, Docker must be running); the report is in
 * build/reports/cucumber.
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "io.gymcrm.workload.component")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "summary, html:build/reports/cucumber/trainer-workload.html")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
public class TrainerWorkloadComponentTest {
}
