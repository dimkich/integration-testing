package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.AfterTest;
import io.github.dimkich.integration.testing.BeforeTest;
import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.execution.StubMap;
import io.github.dimkich.integration.testing.web.stub.WebStubCall;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry of web stubs active for the current test nodes.
 * <p>
 * Each test node validates and compiles its stubs once into an entry list. The node appends
 * its entries in reverse declaration order to one shared stub map on {@link #before(Test)} and
 * removes the same entries on {@link #after(Test)}. Exact paths are stored in the map by path
 * and fallback stubs under a reserved key; lookup scans the list backward so child tests win
 * over parents.
 */
@Slf4j
@RequiredArgsConstructor
public class WebStubRegistry implements BeforeTest, AfterTest {
    private static final String FALLBACK_KEY = "";

    private final WebStubMatcher matcher;

    private final StubMap<String, Entry> stubs = new StubMap<>();
    private final Map<Test, List<Entry>> active = new IdentityHashMap<>();

    /**
     * Adds the stubs of the given test node.
     * <p>
     * Stubs are validated and compiled before the map is touched, so a misconfigured stub fails
     * the test without leaving partially added entries.
     *
     * @param test test node that is about to start
     */
    @Override
    public void before(Test test) {
        List<WebStubCall> webStubs = test.getWebStubCall();
        if (webStubs.isEmpty()) {
            return;
        }
        for (WebStubCall stub : webStubs) {
            stub.validate();
        }
        List<Entry> entries = new ArrayList<>(webStubs.size());
        for (WebStubCall stub : webStubs) {
            entries.add(new Entry(stub, WebStubCriteria.of(stub)));
        }
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry entry = entries.get(i);
            stubs.addLast(key(entry), entry);
        }
        active.put(test, entries);
        log.trace("Added {} web stubs of {}", webStubs.size(), test.getFullName());
    }

    /**
     * Removes the stubs added by the given test node.
     *
     * @param test test node that has just finished
     */
    @Override
    public void after(Test test) {
        List<Entry> entries = active.remove(test);
        if (entries == null) {
            return;
        }
        for (Entry entry : entries) {
            stubs.remove(key(entry), entry);
        }
    }

    /**
     * Finds the first matching stub. Exact paths are checked before fallback stubs.
     *
     * @param exchange request and its routing context
     * @return matching stub or {@code null}
     */
    public WebStubCall find(WebExchange exchange) {
        WebStubCall stub = find(exchange, stubs.get(exchange.path()));
        if (stub == null) {
            stub = find(exchange, stubs.get(FALLBACK_KEY));
        }
        return stub;
    }

    private WebStubCall find(WebExchange exchange, List<Entry> entries) {
        if (entries == null) {
            return null;
        }
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry entry = entries.get(i);
            if (matcher.matches(entry.criteria(), exchange)) {
                entry.call().markUsed();
                return entry.call();
            }
        }
        return null;
    }

    private static String key(Entry entry) {
        String path = entry.criteria().exactPath();
        return path == null ? FALLBACK_KEY : path;
    }

    private record Entry(WebStubCall call, WebStubCriteria criteria) {
    }
}
