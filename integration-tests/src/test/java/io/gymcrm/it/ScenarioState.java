package io.gymcrm.it;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What one scenario has done so far; Cucumber (picocontainer) creates one per scenario and hands it to every
 * step class. People are named in the features ("John Smith"); Gym CRM generates their usernames, so the
 * same name is a different user in every scenario (John.Smith, John.Smith1, ...).
 */
public class ScenarioState {

    /** A registered user: the generated username and a token for the API. */
    public record Account(String username, String token) {
    }

    private final HttpApi api = new HttpApi(Stack.gymCrmUrl());
    private final Map<String, Account> accounts = new HashMap<>();
    private HttpApi.Response response;

    public HttpApi api() {
        return api;
    }

    public void remember(String name, Account account) {
        accounts.put(name, account);
    }

    public Account account(String name) {
        assertThat(accounts).as("\"%s\" wasn't registered in this scenario", name).containsKey(name);
        return accounts.get(name);
    }

    public HttpApi.Response response() {
        assertThat(response).as("no request was sent yet").isNotNull();
        return response;
    }

    public void response(HttpApi.Response response) {
        this.response = response;
    }
}
