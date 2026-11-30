package io.gymcrm.it;

import io.cucumber.java.After;
import io.cucumber.java.AfterAll;
import io.cucumber.java.BeforeAll;

import java.util.List;

/** Starts the system once before the first scenario and removes it after the last one. */
public class StackHooks {

    @BeforeAll
    public static void startTheSystem() {
        Stack.start();
    }

    @AfterAll
    public static void removeTheSystem() {
        Stack.stop();
    }

    /** A failed outage scenario must not leave a service stopped for the scenarios after it. */
    @After
    public void restartStoppedServices() {
        for (String service : List.of(Stack.MONGODB, Stack.ACTIVEMQ, Stack.TRAINER_WORKLOAD)) {
            if (!Stack.isRunning(service)) {
                Stack.startService(service);
            }
        }
    }
}
