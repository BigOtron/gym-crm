package io.gymcrm.workload.component.steps;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.Before;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import io.gymcrm.workload.component.ScenarioState;
import io.gymcrm.workload.messaging.MessagingProperties;
import io.gymcrm.workload.repository.TrainerWorkloadRepository;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.TextMessage;
import org.springframework.jms.core.JmsTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.fail;

/** Training events put on the queue the way Gym CRM sends them, and waiting until they're processed. */
public class EventSteps {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    private final ScenarioState state;
    private final TrainerWorkloadRepository repository;
    private final JmsTemplate jms;
    private final MessagingProperties properties;
    private String lastBody;

    public EventSteps(ScenarioState state, TrainerWorkloadRepository repository,
                      ConnectionFactory connectionFactory, MessagingProperties properties) {
        this.state = state;
        this.repository = repository;
        this.properties = properties;
        // Our own template: not transacted, and with a timeout for reading the dead letter queue.
        this.jms = new JmsTemplate(connectionFactory);
    }

    @ParameterType("\\d{4}-\\d{2}-\\d{2}")
    public LocalDate date(String text) {
        return LocalDate.parse(text);
    }

    @ParameterType("\\d{4}-\\d{2}")
    public YearMonth month(String text) {
        return YearMonth.parse(text);
    }

    @Before
    public void emptyTheDeadLetterQueue() {
        jms.setReceiveTimeout(JmsTemplate.RECEIVE_TIMEOUT_NO_WAIT);
        while (jms.receive(properties.deadLetterQueue()) != null) {
            // dead letters of earlier scenarios
        }
    }

    /** An event with every field set; "Anna.Lee" is called Anna Lee and is active. */
    private Map<String, Object> event(String trainer, String action, LocalDate date, int minutes) {
        String[] name = trainer.split("\\.", 2);
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("trainerUsername", state.username(trainer));
        event.put("trainerFirstName", name[0]);
        event.put("trainerLastName", name.length > 1 ? name[1] : name[0]);
        event.put("isActive", true);
        event.put("trainingDate", date.toString());
        event.put("trainingDuration", minutes);
        event.put("actionType", action);
        return event;
    }

    private void send(String body) {
        lastBody = body;
        jms.send(properties.queue(), session -> {
            TextMessage message = session.createTextMessage(body);
            message.setStringProperty("transactionId", "tx-" + UUID.randomUUID());
            return message;
        });
    }

    /** The body of the last message this scenario sent. */
    String lastBody() {
        return lastBody;
    }

    @When("a(n) {word} event for trainer {string} arrives with {int} minutes on {date}")
    public void anEventArrives(String action, String trainer, int minutes, LocalDate date) {
        send(JSON.writeValueAsString(event(trainer, action, date, minutes)));
    }

    @Given("trainer {string} has these trainings:")
    @When("these events for trainer {string} arrive:")
    public void theseEventsArrive(String trainer, DataTable events) {
        for (Map<String, String> row : events.asMaps()) {
            anEventArrives(row.getOrDefault("action", "ADD"), trainer, Integer.parseInt(row.get("minutes")),
                    LocalDate.parse(row.get("date")));
        }
    }

    @When("an ADD event for trainer {string} arrives with the name {string} {string} and status {word}")
    public void anEventWithNameAndStatus(String trainer, String firstName, String lastName, String status) {
        Map<String, Object> event = event(trainer, "ADD", LocalDate.of(2026, 12, 1), 15);
        event.put("trainerFirstName", firstName);
        event.put("trainerLastName", lastName);
        event.put("isActive", "active".equals(status));
        send(JSON.writeValueAsString(event));
    }

    @When("an event for trainer {string} arrives without {string}")
    public void anEventWithout(String trainer, String field) {
        Map<String, Object> event = event(trainer, "ADD", LocalDate.of(2026, 11, 20), 60);
        event.remove(field);
        send(JSON.writeValueAsString(event));
    }

    @When("an event for trainer {string} arrives with {string} set to {string}")
    public void anEventWithAValue(String trainer, String field, String value) {
        Map<String, Object> event = event(trainer, "ADD", LocalDate.of(2026, 11, 20), 60);
        event.put(field, value);
        send(JSON.writeValueAsString(event));
    }

    @When("a message that isn't JSON arrives")
    public void notJson() {
        send("ADD 60 minutes for Anna.Lee");
    }

    /**
     * Waits until every message sent so far is processed. The queue has one consumer and keeps the order, so
     * once a marker event sent last has been applied, everything before it has been handled too.
     */
    void waitUntilProcessed() {
        String marker = "Marker-" + UUID.randomUUID();
        jms.send(properties.queue(), session -> session.createTextMessage(JSON.writeValueAsString(Map.of(
                "trainerUsername", marker, "trainerFirstName", "Marker", "trainerLastName", "Event",
                "isActive", true, "trainingDate", "2000-01-01", "trainingDuration", 1, "actionType", "ADD"))));
        Instant deadline = Instant.now().plus(TIMEOUT);
        while (repository.findByTrainerUsername(marker).isEmpty()) {
            if (Instant.now().isAfter(deadline)) {
                fail("The events were not processed within " + TIMEOUT);
            }
            sleep();
        }
        repository.delete(repository.findByTrainerUsername(marker).orElseThrow());
    }

    /** The next dead letter, waiting up to the timeout for it. */
    jakarta.jms.Message nextDeadLetter() {
        jms.setReceiveTimeout(TIMEOUT.toMillis());
        return jms.receive(properties.deadLetterQueue());
    }

    private static void sleep() {
        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
