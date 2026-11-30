package io.gymcrm.it;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.InspectContainerResponse;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.containers.wait.strategy.Wait;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

/**
 * The whole system from compose.yml (PostgreSQL, ActiveMQ, MongoDB, Eureka, Trainer Workload, Gym CRM),
 * started once for all scenarios by Testcontainers with the images built from the current code.
 * compose.it.yml removes the fixed names and ports, so it runs next to a developer's own stack; the tests
 * reach the services through Testcontainers' proxy.
 */
public final class Stack {

    public static final String GYM_CRM = "gym-crm";
    public static final String TRAINER_WORKLOAD = "trainer-workload";
    public static final String ACTIVEMQ = "activemq";
    public static final String MONGODB = "mongodb";

    private static final Duration STARTUP = Duration.ofMinutes(15);
    private static ComposeContainer compose;

    private Stack() {
    }

    public static synchronized void start() {
        if (compose != null) {
            return;
        }
        File logs = new File(root(), "integration-tests/build/logs");
        logs.mkdirs();
        compose = new ComposeContainer(mergedComposeFile())
                // Images from the current code; -Dintegration.build=false reuses those of the last run instead
                // (faster when only the tests changed).
                .withBuild(!"false".equals(System.getProperty("integration.build")))
                // The images exist only locally: don't try to pull them first.
                .withPull(false)
                .withRemoveVolumes(true)
                .withStartupTimeout(STARTUP)
                .withExposedService(GYM_CRM, 8080, Wait.forHealthcheck().withStartupTimeout(STARTUP))
                .withExposedService(TRAINER_WORKLOAD, 8081, Wait.forHealthcheck().withStartupTimeout(STARTUP))
                .withExposedService(ACTIVEMQ, 61616, Wait.forHealthcheck().withStartupTimeout(STARTUP))
                .withExposedService(MONGODB, 27017, Wait.forHealthcheck().withStartupTimeout(STARTUP));
        // Each service's log in integration-tests/build/logs, to see what happened when a scenario fails.
        for (String service : new String[] {GYM_CRM, TRAINER_WORKLOAD, ACTIVEMQ, MONGODB}) {
            compose.withLogConsumer(service, new FileLogConsumer(new File(logs, service + ".log")));
        }
        compose.start();
    }

    /**
     * compose.yml with compose.it.yml applied, as one file. Testcontainers refuses a file with container_name
     * in it, even when an override removes it, so Docker Compose merges the two first.
     */
    private static File mergedComposeFile() {
        File root = root();
        File merged = new File(root, "integration-tests/build/compose.it.merged.yml");
        merged.getParentFile().mkdirs();
        try {
            Process process = new ProcessBuilder("docker", "compose",
                    "-f", "compose.yml", "-f", "integration-tests/src/test/resources/compose.it.yml",
                    "config", "--no-normalize", "--output", merged.getPath())
                    .directory(root)
                    .redirectErrorStream(true)
                    .start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.waitFor() != 0) {
                throw new IllegalStateException("docker compose config failed: " + output);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Can't run docker compose", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        return merged;
    }

    /** The repository root, where compose.yml is. */
    private static File root() {
        return new File(System.getProperty("gymcrm.root", "..")).getAbsoluteFile();
    }

    public static synchronized void stop() {
        if (compose != null) {
            compose.stop();
            compose = null;
        }
    }

    public static String gymCrmUrl() {
        return "http://" + compose.getServiceHost(GYM_CRM, 8080) + ":" + compose.getServicePort(GYM_CRM, 8080);
    }

    public static String brokerUrl() {
        return "tcp://" + compose.getServiceHost(ACTIVEMQ, 61616) + ":" + compose.getServicePort(ACTIVEMQ, 61616);
    }

    public static String mongoHostAndPort() {
        return compose.getServiceHost(MONGODB, 27017) + ":" + compose.getServicePort(MONGODB, 27017);
    }

    private static String containerId(String service) {
        return compose.getContainerByServiceName(service)
                .map(ContainerState::getContainerId)
                .orElseThrow(() -> new IllegalStateException("No container for service " + service));
    }

    /** Stops one service's container (like a crash or an outage); its data stays. */
    public static void stopService(String service) {
        docker().stopContainerCmd(containerId(service)).exec();
    }

    /** Starts a stopped service again and waits until its health check passes. */
    public static void startService(String service) {
        String id = containerId(service);
        docker().startContainerCmd(id).exec();
        Instant deadline = Instant.now().plus(Duration.ofMinutes(3));
        while (!healthy(id)) {
            if (Instant.now().isAfter(deadline)) {
                throw new IllegalStateException(service + " didn't become healthy after a restart");
            }
            pause(Duration.ofSeconds(1));
        }
    }

    public static boolean isRunning(String service) {
        return Boolean.TRUE.equals(docker().inspectContainerCmd(containerId(service)).exec().getState().getRunning());
    }

    private static boolean healthy(String id) {
        InspectContainerResponse.ContainerState state = docker().inspectContainerCmd(id).exec().getState();
        return state.getHealth() != null && "healthy".equals(state.getHealth().getStatus());
    }

    private static DockerClient docker() {
        return DockerClientFactory.instance().client();
    }

    public static void pause(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
