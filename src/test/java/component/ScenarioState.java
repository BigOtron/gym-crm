package component;

import component.support.HttpApi;
import io.cucumber.spring.ScenarioScope;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * What one scenario has done so far, shared by its step classes; a new instance for every scenario.
 * People are named in the features ("John Smith"); Gym CRM generates their usernames, so the same name gets
 * a different username in every scenario (John.Smith, John.Smith1, ...) and scenarios don't affect each other.
 */
@Component
@ScenarioScope
public class ScenarioState {

    /** A registered user: the generated username and password, and a token to call the API with. */
    public record Account(String username, String password, String token) {
    }

    private final HttpApi api;
    private final Map<String, Account> accounts = new HashMap<>();
    private HttpApi.Response response;
    private String transactionId;

    public ScenarioState(@Value("${local.server.port}") int port) {
        this.api = new HttpApi("http://localhost:" + port);
    }

    /** Gym CRM, called over HTTP. */
    public HttpApi api() {
        return api;
    }

    public void remember(String name, Account account) {
        accounts.put(name, account);
    }

    public Account account(String name) {
        Account account = accounts.get(name);
        assertNotNull(account, "\"" + name + "\" wasn't registered in this scenario");
        return account;
    }

    public HttpApi.Response response() {
        assertNotNull(response, "no request was sent yet");
        return response;
    }

    public void response(HttpApi.Response response) {
        this.response = response;
    }

    /** The transaction id the last request was sent with. */
    public String transactionId() {
        return transactionId;
    }

    public void transactionId(String transactionId) {
        this.transactionId = transactionId;
    }
}
