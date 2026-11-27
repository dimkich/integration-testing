package io.github.dimkich.integration.testing.web.client;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Test HTTP clients declared by {@link io.github.dimkich.integration.testing.web.EnableTestWeb}.
 * <p>
 * Every {@code @EnableTestWeb.HttpClient} declaration becomes one {@link TestHttpClient} bean.
 * A connection element selects its client by the {@code client} attribute; when only one client is
 * declared, the attribute can be omitted.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class TestHttpClients {
    private final Map<String, TestHttpClient> clients;
    @Getter
    private final List<String> names;

    /**
     * Creates a registry from all {@link TestHttpClient} beans of the context.
     *
     * @param beans client beans by bean name
     * @param names declared client names in declaration order
     * @return client registry
     */
    public static TestHttpClients of(Map<String, TestHttpClient> beans, List<String> names) {
        Map<String, TestHttpClient> clients = new LinkedHashMap<>();
        for (String name : names) {
            TestHttpClient client = beans.get(name);
            if (client == null) {
                throw new IllegalStateException("Test HTTP client bean [" + name + "] is not registered");
            }
            clients.put(name, client);
        }
        return new TestHttpClients(clients, names);
    }

    /**
     * @return {@code true} when the test declares no client
     */
    public boolean isEmpty() {
        return clients.isEmpty();
    }

    /**
     * @return {@code true} when clients use a real embedded servlet container
     */
    public boolean isEmbedded() {
        return clients.values().stream().findFirst().map(TestHttpClient::isEmbedded).orElse(false);
    }

    /**
     * Resolves the client of a connection.
     *
     * @param client client name from the connection declaration, may be empty
     * @return resolved client
     * @throws IllegalStateException when the client is not declared, unknown, or ambiguous
     */
    public TestHttpClient resolve(String client) {
        if (clients.isEmpty()) {
            throw new IllegalStateException("Test HTTP client is not enabled; declare "
                    + "@EnableTestWeb(httpClients = @EnableTestWeb.HttpClient)");
        }
        if (StringUtils.hasText(client)) {
            TestHttpClient resolved = clients.get(client);
            if (resolved == null) {
                throw new IllegalStateException("Unknown test HTTP client [" + client
                        + "]; declared clients: " + names);
            }
            return resolved;
        }
        if (clients.size() == 1) {
            return clients.values().iterator().next();
        }
        throw new IllegalStateException("Several test HTTP clients are declared " + names
                + "; specify the client attribute of the connection");
    }

    /**
     * Clears cookies stored by every client.
     */
    public void clearCookies() {
        clients.values().forEach(TestHttpClient::clearCookies);
    }
}
