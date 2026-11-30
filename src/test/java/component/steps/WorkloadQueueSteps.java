package component.steps;

import component.ScenarioState;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.Before;
import io.cucumber.java.en.Then;
import io.gymcrm.integration.workload.WorkloadProperties;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.TextMessage;
import org.springframework.jms.core.JmsTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The workload queue, read the way the Trainer Workload service reads it. Gym CRM sends a message only when
 * its database transaction commits, which happens before it answers, so a short wait is enough.
 */
public class WorkloadQueueSteps {

    /** A message from the queue: its JSON body and the transaction id property. */
    record WorkloadMessage(JsonNode body, String transactionId) {

        String action() {
            return body.get("actionType").asString();
        }

        String trainer() {
            return body.get("trainerUsername").asString();
        }

        String date() {
            return body.get("trainingDate").asString();
        }

        int minutes() {
            return body.get("trainingDuration").asInt();
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ScenarioState state;
    private final JmsTemplate jms;
    private final String queue;

    public WorkloadQueueSteps(ScenarioState state, ConnectionFactory connectionFactory, WorkloadProperties properties) {
        this.state = state;
        // Our own template, not the application's transacted one.
        this.jms = new JmsTemplate(connectionFactory);
        this.queue = properties.queue();
    }

    @Before
    public void emptyTheQueue() {
        jms.setReceiveTimeout(JmsTemplate.RECEIVE_TIMEOUT_NO_WAIT);
        while (jms.receive(queue) != null) {
            // messages of earlier scenarios' trainings
        }
    }

    /** Everything on the queue now, waiting up to 2 s for the first message. */
    List<WorkloadMessage> receiveAll() {
        List<WorkloadMessage> messages = new ArrayList<>();
        jms.setReceiveTimeout(2000);
        Message message;
        while ((message = jms.receive(queue)) != null) {
            messages.add(read((TextMessage) message));
            jms.setReceiveTimeout(300);
        }
        return messages;
    }

    private static WorkloadMessage read(TextMessage message) {
        try {
            return new WorkloadMessage(JSON.readTree(message.getText()), message.getStringProperty("transactionId"));
        } catch (JMSException e) {
            throw new IllegalStateException(e);
        }
    }

    @Then("an {word} message for {string} is sent with {int} minutes on {date} and the request's transaction id")
    public void aMessageIsSent(String action, String trainer, int minutes, LocalDate date) {
        List<WorkloadMessage> messages = receiveAll();

        assertThat(messages).hasSize(1);
        WorkloadMessage message = messages.get(0);
        assertThat(message.action()).isEqualTo(action);
        assertThat(message.trainer()).isEqualTo(state.account(trainer).username());
        assertThat(message.body().get("trainerFirstName").asString()).isEqualTo(trainer.split(" ")[0]);
        assertThat(message.body().get("trainerLastName").asString()).isEqualTo(trainer.split(" ")[1]);
        assertThat(message.body().get("isActive").asBoolean()).isTrue();
        assertThat(message.date()).isEqualTo(date.toString());
        assertThat(message.minutes()).isEqualTo(minutes);
        assertThat(message.transactionId()).isEqualTo(state.transactionId());
    }

    @Then("these messages are sent:")
    public void theseMessagesAreSent(DataTable expected) {
        List<String> received = receiveAll().stream()
                .sorted(Comparator.comparing(WorkloadMessage::date))
                .map(message -> message.action() + " " + message.trainer() + " " + message.date() + " "
                        + message.minutes())
                .toList();

        List<String> wanted = expected.asMaps().stream()
                .map((Map<String, String> row) -> row.get("action") + " "
                        + state.account(row.get("trainer")).username() + " " + row.get("date") + " "
                        + row.get("minutes"))
                .toList();
        assertThat(received).isEqualTo(wanted);
    }

    @Then("no message is sent")
    public void noMessageIsSent() {
        assertThat(receiveAll()).isEmpty();
    }
}
