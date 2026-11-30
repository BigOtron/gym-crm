package io.gymcrm.it.steps;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.gymcrm.it.HttpApi;
import io.gymcrm.it.ScenarioState;
import io.gymcrm.it.Stack;
import org.bson.Document;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * A trainer's workload as Gym CRM shows it (read from Trainer Workload over REST), and as Trainer Workload
 * stored it in MongoDB. Trainings reach Trainer Workload through the queue a moment after Gym CRM answered,
 * so the steps wait until the expected numbers appear ("eventually").
 */
public class WorkloadSteps {

    /** The service's own MongoDB user, as created by docker/mongodb/create-workload-user.js (compose defaults). */
    private static final String MONGO_USER = "workload:docker-demo-only-mongo-password";
    private static final Duration EVENTUALLY = Duration.ofMinutes(3);

    private final ScenarioState state;

    public WorkloadSteps(ScenarioState state) {
        this.state = state;
    }

    private HttpApi.Response readWorkload(String trainer) {
        return state.api().get("/api/trainers/" + state.account(trainer).username() + "/workload",
                state.account(trainer).token());
    }

    /** year-month → minutes, from Gym CRM's workload response. */
    private static Map<YearMonth, Integer> minutesByMonth(JsonNode workload) {
        Map<YearMonth, Integer> minutes = new TreeMap<>();
        for (JsonNode year : workload.get("years")) {
            for (JsonNode month : year.get("months")) {
                minutes.put(YearMonth.of(year.get("year").asInt(), month.get("month").asInt()),
                        month.get("trainingSummaryDuration").asInt());
            }
        }
        return minutes;
    }

    /** Reads the workload until it matches, or fails after a while with the last answer. */
    private JsonNode eventually(String trainer, String what, Predicate<HttpApi.Response> matches) {
        Instant deadline = Instant.now().plus(EVENTUALLY);
        HttpApi.Response last = readWorkload(trainer);
        while (!matches.test(last)) {
            if (Instant.now().isAfter(deadline)) {
                fail("%s never saw %s; last answer %d %s", trainer, what, last.status(), last.body());
            }
            Stack.pause(Duration.ofSeconds(1));
            last = readWorkload(trainer);
        }
        return last.body();
    }

    @Then("{string} eventually sees {int} minutes in {month}")
    public void eventuallySees(String trainer, int minutes, YearMonth month) {
        eventually(trainer, minutes + " minutes in " + month, response -> response.status() == 200
                && Integer.valueOf(minutes).equals(minutesByMonth(response.body()).get(month)));
    }

    @Then("{string} eventually sees these minutes:")
    public void eventuallySeesThese(String trainer, DataTable expected) {
        Map<YearMonth, Integer> wanted = new TreeMap<>();
        for (Map<String, String> row : expected.asMaps()) {
            wanted.put(YearMonth.of(Integer.parseInt(row.get("year")), Integer.parseInt(row.get("month"))),
                    Integer.parseInt(row.get("minutes")));
        }
        eventually(trainer, wanted.toString(), response -> response.status() == 200
                && minutesByMonth(response.body()).equals(wanted));
    }

    @Then("{string} eventually sees no minutes at all")
    public void eventuallySeesNoMinutes(String trainer) {
        eventually(trainer, "an empty workload", response -> response.status() == 200
                && minutesByMonth(response.body()).isEmpty());
    }

    @Then("{string} sees no minutes at all")
    public void seesNoMinutes(String trainer) {
        HttpApi.Response response = readWorkload(trainer);
        assertThat(response.status()).isEqualTo(200);
        assertThat(minutesByMonth(response.body())).isEmpty();
    }

    @Then("{string} can't read their workload: status {int}")
    public void cantReadTheirWorkload(String trainer, int status) {
        eventually(trainer, "status " + status, response -> response.status() == status);
    }

    @Then("MongoDB stores {string} as active with {int} minutes in {month}")
    public void mongoDbStores(String trainer, int minutes, YearMonth month) {
        try (MongoClient mongo = MongoClients.create("mongodb://" + MONGO_USER + "@" + Stack.mongoHostAndPort()
                + "/trainer-workload?directConnection=true")) {
            Document summary = mongo.getDatabase("trainer-workload").getCollection("trainer_workloads")
                    .find(new Document("trainerUsername", state.account(trainer).username())).first();

            assertThat(summary).as("the trainer's document").isNotNull();
            assertThat(summary.getString("trainerFirstName")).isEqualTo(trainer.split(" ")[0]);
            assertThat(summary.getString("trainerLastName")).isEqualTo(trainer.split(" ")[1]);
            assertThat(summary.get("trainerStatus")).isEqualTo(true);
            Document year = summary.getList("years", Document.class).stream()
                    .filter(entry -> entry.getInteger("year") == month.getYear()).findFirst().orElseThrow();
            List<Document> months = year.getList("months", Document.class);
            assertThat(months).anySatisfy(entry -> {
                assertThat(entry.getInteger("month")).isEqualTo(month.getMonthValue());
                assertThat(entry.getInteger("trainingsSummaryDuration")).isEqualTo(minutes);
            });
        }
    }
}
