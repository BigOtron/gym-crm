package io.gymcrm.it.steps;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.gymcrm.it.HttpApi;
import io.gymcrm.it.ScenarioState;
import io.gymcrm.it.ScenarioState.Account;
import io.gymcrm.it.Stack;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Users of Gym CRM: registering, adding trainings, deleting their profile. */
public class GymCrmSteps {

    /** Training type name → id, read once from Gym CRM. */
    private static final Map<String, Long> TRAINING_TYPES = new HashMap<>();

    private final ScenarioState state;

    public GymCrmSteps(ScenarioState state) {
        this.state = state;
    }

    @ParameterType("\\d{4}-\\d{2}-\\d{2}")
    public LocalDate date(String text) {
        return LocalDate.parse(text);
    }

    @ParameterType("\\d{4}-\\d{2}")
    public YearMonth month(String text) {
        return YearMonth.parse(text);
    }

    private static Map<String, Object> nameOf(String fullName) {
        String[] parts = fullName.split(" ", 2);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", parts[0]);
        body.put("lastName", parts[1]);
        return body;
    }

    private Account register(String type, Map<String, Object> body) {
        HttpApi.Response response = state.api().post("/api/" + type, null, HttpApi.json(body));
        assertThat(response.status()).as("registration: %s", response.body()).isEqualTo(201);
        return new Account(response.body().get("username").asString(), response.body().get("token").asString());
    }

    private long trainingType(String name) {
        synchronized (TRAINING_TYPES) {
            if (TRAINING_TYPES.isEmpty()) {
                Account reader = register("trainees", nameOf("Type Reader"));
                for (JsonNode type : state.api().get("/api/training-types", reader.token()).body()) {
                    TRAINING_TYPES.put(type.get("trainingType").asString(), type.get("id").asLong());
                }
            }
            assertThat(TRAINING_TYPES).containsKey(name);
            return TRAINING_TYPES.get(name);
        }
    }

    @Given("a trainee {string}")
    public void aTrainee(String name) {
        state.remember(name, register("trainees", nameOf(name)));
    }

    @Given("a trainer {string} specialised in {string}")
    public void aTrainer(String name, String trainingType) {
        Map<String, Object> body = nameOf(name);
        body.put("specializationId", trainingType(trainingType));
        state.remember(name, register("trainers", body));
    }

    private HttpApi.Response addTraining(String trainee, String trainerUsername, int minutes, LocalDate date) {
        HttpApi.Response response = state.api().post("/api/trainings", state.account(trainee).token(),
                HttpApi.json(Map.of(
                        "traineeUsername", state.account(trainee).username(),
                        "trainerUsername", trainerUsername,
                        "trainingName", "Session " + UUID.randomUUID().toString().substring(0, 8),
                        "trainingDate", date.toString(),
                        "trainingDuration", minutes)));
        state.response(response);
        return response;
    }

    @When("{string} adds a {int} minute training with {string} on {date}")
    public void addsATraining(String trainee, int minutes, String trainer, LocalDate date) {
        addTraining(trainee, state.account(trainer).username(), minutes, date);
    }

    /** Set-up: the training must be saved, or the rest of the scenario means nothing. */
    @Given("{string} added a {int} minute training with {string} on {date}")
    public void addedATraining(String trainee, int minutes, String trainer, LocalDate date) {
        HttpApi.Response response = addTraining(trainee, state.account(trainer).username(), minutes, date);
        assertThat(response.status()).as("adding the training: %s", response.body()).isEqualTo(200);
    }

    /**
     * After a restart the broker may have a new IP address, and Java keeps resolved addresses for 30 s, so
     * Gym CRM may refuse a training (503, nothing saved) for up to half a minute before it reaches the broker.
     */
    @Then("{string} can add a {int} minute training with {string} on {date} again within a minute")
    public void canAddATrainingAgain(String trainee, int minutes, String trainer, LocalDate date) {
        Instant deadline = Instant.now().plus(Duration.ofMinutes(1));
        HttpApi.Response response = addTraining(trainee, state.account(trainer).username(), minutes, date);
        while (response.status() == 503 && Instant.now().isBefore(deadline)) {
            Stack.pause(Duration.ofSeconds(2));
            response = addTraining(trainee, state.account(trainer).username(), minutes, date);
        }
        assertThat(response.status()).as("adding the training: %s", response.body()).isEqualTo(200);
    }

    @When("{string} adds a {int} minute training with the unknown trainer {string} on {date}")
    public void addsATrainingWithAnUnknownTrainer(String trainee, int minutes, String trainer, LocalDate date) {
        addTraining(trainee, trainer, minutes, date);
    }

    @When("{string} adds these trainings with {string}:")
    public void addsTheseTrainings(String trainee, String trainer, DataTable trainings) {
        for (Map<String, String> row : trainings.asMaps()) {
            HttpApi.Response response = addTraining(trainee, state.account(trainer).username(),
                    Integer.parseInt(row.get("minutes")), LocalDate.parse(row.get("date")));
            assertThat(response.status()).as("adding %s: %s", row, response.body()).isEqualTo(200);
        }
    }

    @When("{string} deletes their profile")
    public void deletesTheirProfile(String trainee) {
        state.response(state.api().delete("/api/trainees/" + state.account(trainee).username(),
                state.account(trainee).token()));
    }

    @Then("the response status is {int}")
    public void theResponseStatusIs(int status) {
        assertThat(state.response().status()).as("body: %s", state.response().body()).isEqualTo(status);
    }

    @Then("{string} has no trainings")
    public void hasNoTrainings(String trainee) {
        HttpApi.Response trainings = state.api().get(
                "/api/trainees/" + state.account(trainee).username() + "/trainings", state.account(trainee).token());
        assertThat(trainings.status()).isEqualTo(200);
        assertThat(trainings.body().isEmpty()).as("trainings: %s", trainings.body()).isTrue();
    }
}
