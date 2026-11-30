package integration.workload;

import org.apache.activemq.broker.BrokerService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import support.WebTestBase;

import java.io.IOException;
import java.net.ServerSocket;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Gym CRM must send messages again once a broker that went down is back. */
class BrokerRestartIntegrationTest extends WebTestBase {

    private static final int PORT = freePort();
    private static BrokerService broker = startBroker();

    private static final String TRAINING = """
            {"traineeUsername":"John.Smith","trainerUsername":"Anna.Lee","trainingName":"Evening yoga",
             "trainingDate":"2026-11-20","trainingDuration":60}""";

    @DynamicPropertySource
    static void brokerUrl(DynamicPropertyRegistry registry) {
        registry.add("gymcrm.workload.enabled", () -> "true");
        registry.add("spring.activemq.broker-url", () -> "tcp://localhost:" + PORT + "?connectionTimeout=2000");
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static BrokerService startBroker() {
        try {
            BrokerService service = new BrokerService();
            service.setBrokerName("restart-test");
            service.setPersistent(false);
            service.setUseJmx(false);
            service.setUseShutdownHook(false);
            service.addConnector("tcp://localhost:" + PORT);
            service.start();
            service.waitUntilStarted();
            return service;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @AfterAll
    static void stopBroker() throws Exception {
        broker.stop();
    }

    @Test
    void sendsAgainOnceTheBrokerIsBack() throws Exception {
        mvc.perform(json(post("/api/trainings"), john, TRAINING)).andExpect(status().isOk());

        broker.stop();
        broker.waitUntilStopped();
        mvc.perform(json(post("/api/trainings"), john, TRAINING)).andExpect(status().isServiceUnavailable());

        broker = startBroker();
        mvc.perform(json(post("/api/trainings"), john, TRAINING)).andExpect(status().isOk());
    }
}
