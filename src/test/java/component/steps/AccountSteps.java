package component.steps;

import component.ScenarioState;
import component.ScenarioState.Account;
import component.support.HttpApi;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Registering, logging in and the answers that come back. */
public class AccountSteps {

    private final ScenarioState state;
    private final JdbcTemplate jdbc;

    public AccountSteps(ScenarioState state, JdbcTemplate jdbc) {
        this.state = state;
        this.jdbc = jdbc;
    }

    /** "John Smith" → firstName John, lastName Smith. */
    static Map<String, Object> nameOf(String fullName) {
        String[] parts = fullName.split(" ", 2);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", parts[0]);
        body.put("lastName", parts.length > 1 ? parts[1] : "");
        return body;
    }

    private HttpApi.Response register(String type, Map<String, Object> body) {
        HttpApi.Response response = state.api().post("/api/" + type, null, HttpApi.json(body));
        state.response(response);
        return response;
    }

    private void registered(String name, HttpApi.Response response) {
        assertThat(response.status()).as("registration of %s: %s", name, response.body()).isEqualTo(201);
        state.remember(name, new Account(response.body().get("username").asString(),
                response.body().get("password").asString(), response.body().get("token").asString()));
    }

    @Given("a trainee {string}")
    public void aTrainee(String name) {
        registered(name, register("trainees", nameOf(name)));
    }

    @Given("a trainer {string} specialised in {string}")
    public void aTrainer(String name, String trainingType) {
        Map<String, Object> body = nameOf(name);
        body.put("specializationId", jdbc.queryForObject(
                "select id from training_type where training_type_name = ?", Long.class, trainingType));
        registered(name, register("trainers", body));
    }

    @When("{string} registers as a trainee")
    public void registersAsATrainee(String name) {
        HttpApi.Response response = register("trainees", nameOf(name));
        if (response.status() == 201) {
            registered(name, response);
        }
    }

    @When("a trainee registers with first name {string} and last name {string}")
    public void registersWith(String firstName, String lastName) {
        register("trainees", Map.of("firstName", firstName, "lastName", lastName));
    }

    @When("{string} logs in with their password")
    public void logsIn(String name) {
        logsInWith(name, state.account(name).password());
    }

    @When("{string} logs in with the password {string}")
    public void logsInWith(String name, String password) {
        state.response(state.api().post("/api/auth/login", null, HttpApi.json(
                Map.of("username", state.account(name).username(), "password", password))));
    }

    @When("someone without a token asks for the training types")
    public void withoutToken() {
        state.response(state.api().get("/api/training-types", null));
    }

    @Then("the response status is {int}")
    public void theResponseStatusIs(int status) {
        assertThat(state.response().status()).as("response body: %s", state.response().body()).isEqualTo(status);
    }

    @Then("the response contains a username starting with {string} and a password")
    public void usernameAndPassword(String prefix) {
        assertThat(state.response().body().get("username").asString()).startsWith(prefix);
        assertThat(state.response().body().get("password").asString()).hasSize(10);
    }

    @Then("the response contains a token")
    public void aToken() {
        assertThat(state.response().body().get("token").asString()).isNotBlank();
    }

    @Then("the error lists the field {string}")
    public void theErrorListsTheField(String field) {
        assertThat(state.response().body().get("errors").has(field))
                .as("errors: %s", state.response().body().get("errors")).isTrue();
    }
}
