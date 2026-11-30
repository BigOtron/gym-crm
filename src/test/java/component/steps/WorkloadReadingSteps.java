package component.steps;

import component.ScenarioState;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import support.FakeWorkloadService;
import tools.jackson.databind.JsonNode;

import java.time.YearMonth;

import static component.CucumberSpringConfiguration.WORKLOAD_SERVICE;
import static org.assertj.core.api.Assertions.assertThat;

/** A trainer reading their workload; the Trainer Workload service is a stand-in told how to answer. */
public class WorkloadReadingSteps {

    private final ScenarioState state;
    private final Resilience4JCircuitBreakerFactory circuitBreakers;

    public WorkloadReadingSteps(ScenarioState state, Resilience4JCircuitBreakerFactory circuitBreakers) {
        this.state = state;
        this.circuitBreakers = circuitBreakers;
    }

    @Before
    public void resetTheWorkloadService() {
        WORKLOAD_SERVICE.reset();
        // A failure scenario must not leave the circuit open for the next one.
        circuitBreakers.getCircuitBreakerRegistry().find("trainer-workload").ifPresent(CircuitBreaker::reset);
    }

    @Given("the workload service has {int} minutes in {month} for {string}")
    public void theWorkloadServiceHas(int minutes, YearMonth month, String trainer) {
        WORKLOAD_SERVICE.respond(200, """
                {"trainerUsername":"%s","trainerFirstName":"x","trainerLastName":"x","trainerStatus":"ACTIVE",
                 "years":[{"year":%d,"months":[{"month":%d,"trainingSummaryDuration":%d}]}]}"""
                .formatted(state.account(trainer).username(), month.getYear(), month.getMonthValue(), minutes));
    }

    @Given("the workload service knows nothing about {string}")
    public void theWorkloadServiceKnowsNothing(String trainer) {
        WORKLOAD_SERVICE.respond(404, """
                {"status":404,"detail":"No workload found for trainer %s"}"""
                .formatted(state.account(trainer).username()));
    }

    @Given("the workload service fails with status {int}")
    public void theWorkloadServiceFails(int status) {
        WORKLOAD_SERVICE.respond(status, "");
    }

    @When("{string} reads their workload")
    public void readsTheirWorkload(String trainer) {
        readsTheWorkloadOf(trainer, trainer);
    }

    @When("{string} reads the workload of {string}")
    public void readsTheWorkloadOf(String caller, String trainer) {
        state.response(state.api().get("/api/trainers/" + state.account(trainer).username() + "/workload",
                state.account(caller).token()));
    }

    @Then("the workload shows {int} minutes in {month}")
    public void theWorkloadShows(int minutes, YearMonth month) {
        JsonNode workload = state.response().body();
        assertThat(workload.get("trainerFirstName").asString()).as("the name comes from Gym CRM").isNotEqualTo("x");
        assertThat(workload.get("trainerStatus").asString()).isEqualTo("ACTIVE");
        JsonNode year = workload.get("years").get(0);
        assertThat(year.get("year").asInt()).isEqualTo(month.getYear());
        assertThat(year.get("months").get(0).get("month").asInt()).isEqualTo(month.getMonthValue());
        assertThat(year.get("months").get(0).get("trainingSummaryDuration").asInt()).isEqualTo(minutes);
    }

    @Then("the workload has no months")
    public void theWorkloadHasNoMonths() {
        assertThat(state.response().body().get("years").isEmpty()).as("%s", state.response().body()).isTrue();
    }

    @Then("the workload service was asked for {string} with a service token and the request's transaction id")
    public void askedWithAServiceToken(String trainer) {
        assertThat(WORKLOAD_SERVICE.requests()).hasSize(1);
        FakeWorkloadService.Request request = WORKLOAD_SERVICE.requests().get(0);
        assertThat(request.path()).isEqualTo("/api/trainer-workloads/" + state.account(trainer).username());
        assertThat(request.authorization())
                .as("Gym CRM's own service token, not the user's")
                .startsWith("Bearer ")
                .isNotEqualTo("Bearer " + state.account(trainer).token());
        assertThat(request.transactionId()).isEqualTo(state.response().transactionId());
    }
}
