package io.gymcrm.workload.component.steps;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.gymcrm.workload.component.ScenarioState;
import io.gymcrm.workload.support.TestTokens;
import tools.jackson.databind.JsonNode;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The REST API, called the way Gym CRM calls it (or the way an intruder would). */
public class RestApiSteps {

    private static final String GYM_CRM = TestTokens.bearer("workload.read");

    private final ScenarioState state;
    private final EventSteps events;

    public RestApiSteps(ScenarioState state, EventSteps events) {
        this.state = state;
        this.events = events;
    }

    private void read(String path, String authorization) {
        events.waitUntilProcessed();
        state.get(path, authorization);
    }

    @When("Gym CRM reads the workload of {string}")
    public void gymCrmReadsTheWorkload(String trainer) {
        read("/api/trainer-workloads/" + state.username(trainer), GYM_CRM);
    }

    @When("Gym CRM reads the minutes of {string} in {month}")
    public void gymCrmReadsOneMonth(String trainer, YearMonth month) {
        read("/api/trainer-workloads/%s/years/%d/months/%d".formatted(state.username(trainer), month.getYear(),
                month.getMonthValue()), GYM_CRM);
    }

    @When("Gym CRM reads the minutes of {string} in month {int} of {int}")
    public void gymCrmReadsAMonthNumber(String trainer, int month, int year) {
        read("/api/trainer-workloads/%s/years/%d/months/%d".formatted(state.username(trainer), year, month),
                GYM_CRM);
    }

    @When("a caller without a token reads the workload of {string}")
    public void withoutAToken(String trainer) {
        read("/api/trainer-workloads/" + state.username(trainer), null);
    }

    @When("a caller with a token for the scope {string} reads the workload of {string}")
    public void withAScope(String scope, String trainer) {
        read("/api/trainer-workloads/" + state.username(trainer), TestTokens.bearer(scope));
    }

    @When("a caller with a token signed with another secret reads the workload of {string}")
    public void withAForgedToken(String trainer) {
        read("/api/trainer-workloads/" + state.username(trainer),
                TestTokens.bearer("another-secret-that-is-also-32-bytes-long!!",
                        claims -> claims.claim("scope", "workload.read")));
    }

    @Then("the response status is {int}")
    public void theResponseStatusIs(int status) {
        assertThat(state.response().status()).as("body: %s", state.response().body()).isEqualTo(status);
    }

    @Then("the response shows trainer {string} as {string} with these minutes:")
    public void theResponseShows(String trainer, String status, DataTable expected) {
        JsonNode body = state.response().body();
        assertThat(body.get("trainerUsername").asString()).isEqualTo(state.username(trainer));
        assertThat(body.get("trainerStatus").asString()).isEqualTo(status);
        List<String> months = new ArrayList<>();
        for (JsonNode year : body.get("years")) {
            for (JsonNode month : year.get("months")) {
                months.add(year.get("year").asInt() + "-" + month.get("month").asInt() + ": "
                        + month.get("trainingSummaryDuration").asInt());
            }
        }
        assertThat(months).isEqualTo(expected.asMaps().stream()
                .map(row -> row.get("year") + "-" + row.get("month") + ": " + row.get("minutes")).toList());
    }

    @Then("the response shows {int} minutes")
    public void theResponseShowsMinutes(int minutes) {
        assertThat(state.response().body().get("trainingSummaryDuration").asInt()).isEqualTo(minutes);
    }

    @Then("the response explains {string}")
    public void theResponseExplains(String detail) {
        assertThat(state.response().body().get("detail").asString()).isEqualTo(detail);
    }
}
