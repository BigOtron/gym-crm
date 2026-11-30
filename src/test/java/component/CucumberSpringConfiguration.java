package component;

import io.cucumber.spring.CucumberContextConfiguration;
import io.gymcrm.Application;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import support.FakeWorkloadService;

/**
 * The application context shared by all scenarios: Gym CRM as a whole on a random port, with the workload
 * integration switched on. Messages go to an in-memory broker that the steps read; the workload service it
 * reads from is a stand-in that answers as each scenario tells it.
 */
@CucumberContextConfiguration
@SpringBootTest(classes = Application.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(ScenarioState.class)
public class CucumberSpringConfiguration {

    /** Started once for all scenarios; each scenario tells it how to answer. */
    public static final FakeWorkloadService WORKLOAD_SERVICE = new FakeWorkloadService();

    @DynamicPropertySource
    static void components(DynamicPropertyRegistry registry) {
        registry.add("gymcrm.workload.enabled", () -> "true");
        registry.add("spring.activemq.broker-url", () -> "vm://gym-crm-component?broker.persistent=false"
                + "&broker.useJmx=false&broker.useShutdownHook=false");
        // Eureka is off in tests: the workload service's name points straight at the stand-in.
        registry.add("spring.cloud.discovery.client.simple.instances.trainer-workload[0].uri",
                WORKLOAD_SERVICE::url);
    }
}
