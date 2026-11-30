package component.steps;

import component.ScenarioState;
import component.support.HttpApi;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Adding trainings and deleting trainees through Gym CRM's API. */
public class TrainingSteps {

    private final ScenarioState state;
    private final WorkloadQueueSteps queue;

    public TrainingSteps(ScenarioState state, WorkloadQueueSteps queue) {
        this.state = state;
        this.queue = queue;
    }

    /** 2026-11-20 in a step. */
    @ParameterType("\\d{4}-\\d{2}-\\d{2}")
    public LocalDate date(String text) {
        return LocalDate.parse(text);
    }

    /** 2026-11 in a step. */
    @ParameterType("\\d{4}-\\d{2}")
    public YearMonth month(String text) {
        return YearMonth.parse(text);
    }

    private void addTraining(String token, String trainee, String trainer, int minutes, LocalDate date) {
        String transactionId = "tx-" + UUID.randomUUID();
        state.transactionId(transactionId);
        state.response(state.api().post("/api/trainings", token, HttpApi.json(Map.of(
                "traineeUsername", trainee,
                "trainerUsername", trainer,
                "trainingName", "Evening session",
                "trainingDate", date.toString(),
                "trainingDuration", minutes)), transactionId));
    }

    @When("{string} adds a {int} minute training with {string} on {date}")
    public void addsATraining(String trainee, int minutes, String trainer, LocalDate date) {
        addTraining(state.account(trainee).token(), state.account(trainee).username(),
                state.account(trainer).username(), minutes, date);
    }

    @When("{string} adds a {int} minute training with the unknown trainer {string} on {date}")
    public void addsATrainingWithAnUnknownTrainer(String trainee, int minutes, String trainer, LocalDate date) {
        addTraining(state.account(trainee).token(), state.account(trainee).username(), trainer, minutes, date);
    }

    @When("{string} adds a {int} minute training for {string} with {string} on {date}")
    public void addsATrainingForSomeoneElse(String caller, int minutes, String trainee, String trainer,
                                            LocalDate date) {
        addTraining(state.account(caller).token(), state.account(trainee).username(),
                state.account(trainer).username(), minutes, date);
    }

    /** Set-up: the training exists, and its ADD message is already taken off the queue. */
    @Given("{string} has a {int} minute training with {string} on {date}")
    public void hasATraining(String trainee, int minutes, String trainer, LocalDate date) {
        addsATraining(trainee, minutes, trainer, date);
        assertThat(state.response().status()).as("adding the training: %s", state.response().body()).isEqualTo(200);
        queue.receiveAll();
    }

    @When("{string} deletes their profile")
    public void deletesTheirProfile(String trainee) {
        state.response(state.api().delete("/api/trainees/" + state.account(trainee).username(),
                state.account(trainee).token()));
    }
}
