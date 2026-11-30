package component;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

/**
 * Component tests of Gym CRM, written as Cucumber features (src/test/resources/features). The whole
 * service runs on a random port with its H2 database and an in-memory message broker; the Trainer Workload
 * service, which isn't part of this component, is replaced by a stand-in.
 * <p>
 * Run with the other tests ({@code ./gradlew test}); the report is in build/reports/cucumber.
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "component")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "summary, html:build/reports/cucumber/gym-crm.html")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
public class GymCrmComponentTest {
}
