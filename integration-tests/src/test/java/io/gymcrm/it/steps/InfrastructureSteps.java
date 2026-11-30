package io.gymcrm.it.steps;

import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.gymcrm.it.ScenarioState;
import io.gymcrm.it.Stack;
import jakarta.jms.Connection;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import org.apache.activemq.ActiveMQConnectionFactory;

import static org.assertj.core.api.Assertions.assertThat;

/** Services going down and coming back, and what reaches the queue and the dead letter queue. */
public class InfrastructureSteps {

    /** The broker login of compose.yml (its defaults). */
    private static final String BROKER_USER = "gymcrm";
    private static final String BROKER_PASSWORD = "docker-demo-only-broker-password";
    private static final String QUEUE = "trainer-workload.updates";
    private static final String DEAD_LETTER_QUEUE = "trainer-workload.updates.DLQ";

    private final ScenarioState state;
    private String sentBody;

    public InfrastructureSteps(ScenarioState state) {
        this.state = state;
    }

    @Before
    public void emptyTheDeadLetterQueue() throws JMSException {
        while (receiveDeadLetter(200) != null) {
            // dead letters of earlier scenarios
        }
    }

    @Given("the Trainer Workload service is stopped")
    public void workloadIsStopped() {
        Stack.stopService(Stack.TRAINER_WORKLOAD);
    }

    @Given("MongoDB is stopped")
    public void mongoIsStopped() {
        Stack.stopService(Stack.MONGODB);
    }

    @Given("the message broker is stopped")
    public void brokerIsStopped() {
        Stack.stopService(Stack.ACTIVEMQ);
    }

    @When("the Trainer Workload service is started again")
    public void workloadIsStarted() {
        Stack.startService(Stack.TRAINER_WORKLOAD);
    }

    @When("MongoDB is started again")
    public void mongoIsStarted() {
        Stack.startService(Stack.MONGODB);
    }

    @When("the message broker is started again")
    public void brokerIsStarted() {
        Stack.startService(Stack.ACTIVEMQ);
    }

    @When("a message without a training date for {string} is put on the workload queue")
    public void aMessageWithoutADate(String trainer) throws JMSException {
        sentBody = """
                {"trainerUsername":"%s","trainerFirstName":"Anna","trainerLastName":"Lee","isActive":true,\
                "trainingDuration":60,"actionType":"ADD"}""".formatted(state.account(trainer).username());
        try (Connection connection = connect()) {
            Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            TextMessage message = session.createTextMessage(sentBody);
            message.setStringProperty("transactionId", "tx-integration-invalid");
            session.createProducer(session.createQueue(QUEUE)).send(message);
        }
    }

    @Then("the message arrives in the dead letter queue with the reason {string}")
    public void arrivesInTheDeadLetterQueue(String reason) throws JMSException {
        Message dead = receiveDeadLetter(30_000);

        assertThat(dead).as("nothing in the dead letter queue").isNotNull();
        assertThat(((TextMessage) dead).getText()).isEqualTo(sentBody);
        assertThat(dead.getStringProperty("deadLetterReason")).isEqualTo(reason);
        assertThat(dead.getStringProperty("transactionId")).isEqualTo("tx-integration-invalid");
    }

    @Then("nothing is in the dead letter queue")
    public void nothingIsInTheDeadLetterQueue() throws JMSException {
        assertThat(receiveDeadLetter(1000)).isNull();
    }

    private static Connection connect() throws JMSException {
        Connection connection = new ActiveMQConnectionFactory(BROKER_USER, BROKER_PASSWORD, Stack.brokerUrl())
                .createConnection();
        connection.start();
        return connection;
    }

    private static Message receiveDeadLetter(long timeoutMillis) throws JMSException {
        try (Connection connection = connect()) {
            Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            try (MessageConsumer consumer = session.createConsumer(session.createQueue(DEAD_LETTER_QUEUE))) {
                return consumer.receive(timeoutMillis);
            }
        }
    }
}
