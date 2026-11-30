package io.gymcrm.workload.component.steps;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.gymcrm.workload.component.ScenarioState;
import io.gymcrm.workload.model.TrainerWorkload;
import io.gymcrm.workload.repository.TrainerWorkloadRepository;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.TextMessage;

import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What the service stored in MongoDB, and what it moved to the dead letter queue. */
public class SummarySteps {

    private final ScenarioState state;
    private final EventSteps events;
    private final TrainerWorkloadRepository repository;

    public SummarySteps(ScenarioState state, EventSteps events, TrainerWorkloadRepository repository) {
        this.state = state;
        this.events = events;
        this.repository = repository;
    }

    private TrainerWorkload summaryOf(String trainer) {
        events.waitUntilProcessed();
        return repository.findByTrainerUsername(state.username(trainer))
                .orElseThrow(() -> new AssertionError("no summary for " + trainer));
    }

    @Then("the summary of {string} shows {int} minutes in {month}")
    public void theSummaryShows(String trainer, int minutes, YearMonth month) {
        assertThat(summaryOf(trainer).minutesIn(month)).isEqualTo(minutes);
    }

    @Then("the summary of {string} is:")
    public void theSummaryIs(String trainer, DataTable expected) {
        List<String> stored = summaryOf(trainer).getYears().stream()
                .flatMap(year -> year.getMonths().stream()
                        .map(month -> year.getYear() + "-" + month.getMonth() + ": " + month.getTrainingsSummaryDuration()))
                .toList();
        List<String> wanted = expected.asMaps().stream()
                .map(row -> row.get("year") + "-" + row.get("month") + ": " + row.get("minutes"))
                .toList();
        assertThat(stored).isEqualTo(wanted);
    }

    @Then("the summary of {string} has no months")
    public void theSummaryHasNoMonths(String trainer) {
        assertThat(summaryOf(trainer).getYears()).isEmpty();
    }

    @Then("the summary of {string} has the name {string} {string} and status {word}")
    public void theSummaryHasTheName(String trainer, String firstName, String lastName, String status) {
        TrainerWorkload summary = summaryOf(trainer);
        assertThat(summary.getTrainerFirstName()).isEqualTo(firstName);
        assertThat(summary.getTrainerLastName()).isEqualTo(lastName);
        assertThat(summary.getTrainerStatus()).isEqualTo("active".equals(status));
    }

    @Then("there is no summary for {string}")
    public void thereIsNoSummary(String trainer) {
        events.waitUntilProcessed();
        assertThat(repository.findByTrainerUsername(state.username(trainer))).isEmpty();
    }

    @Then("the message is moved to the dead letter queue with the reason {string}")
    public void movedToTheDeadLetterQueue(String reason) throws JMSException {
        Message dead = events.nextDeadLetter();

        assertThat(dead).as("nothing in the dead letter queue").isNotNull();
        assertThat(((TextMessage) dead).getText()).as("the original body").isEqualTo(events.lastBody());
        assertThat(dead.getStringProperty("deadLetterReason")).startsWith(reason);
    }
}
