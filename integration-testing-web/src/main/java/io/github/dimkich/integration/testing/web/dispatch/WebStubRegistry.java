package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.AfterTest;
import io.github.dimkich.integration.testing.BeforeTest;
import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.web.stub.WebStubCall;
import io.github.dimkich.integration.testing.web.stub.WebStubRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Registry of web stubs active for the current test-node scope.
 * <p>
 * Exact-path stubs are grouped by request path; AntPath stubs, stubs with an empty path and stubs
 * without a request or URL are kept in a separate fallback queue. A test node adds its stubs on
 * {@link #before(Test)} and removes them on {@link #after(Test)}. Scopes are strictly nested,
 * so the stubs of one node always form a contiguous block at the tail of each queue. Matching
 * walks a queue from the tail, therefore the deepest node wins. Exact paths are matched before
 * the fallback queue.
 * <p>
 * The request criteria of a stub are compiled once, when the node starts. The map is mutated by
 * the test thread only, while requests are served by embedded server threads. The read-write
 * lock makes the hand-off explicit: mutations take the write lock, matching takes the read lock.
 */
@Slf4j
@RequiredArgsConstructor
public class WebStubRegistry implements BeforeTest, AfterTest {
    private final WebStubMatcher matcher;

    private final Map<String, ArrayDeque<RegisteredStub>> byPath = new HashMap<>();
    private final ArrayDeque<RegisteredStub> fallback = new ArrayDeque<>();
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    /**
     * Adds the stubs of the given test node.
     * <p>
     * Stubs are validated and compiled before the map is touched, so a misconfigured stub fails
     * the test without leaving partially added entries. Within one node stubs are inserted in
     * reverse declaration order: matching walks the queue from the tail, which restores the XML
     * order.
     *
     * @param test test node that is about to start
     */
    @Override
    public void before(Test test) {
        List<WebStubCall> stubs = test.getWebStubCall();
        if (stubs.isEmpty()) {
            return;
        }
        List<RegisteredStub> registered = new ArrayList<>(stubs.size());
        for (WebStubCall stub : stubs) {
            stub.validate();
            registered.add(new RegisteredStub(stub, WebStubCriteria.of(stub)));
        }
        lock.writeLock().lock();
        try {
            for (int i = registered.size() - 1; i >= 0; i--) {
                add(registered.get(i));
            }
        } finally {
            lock.writeLock().unlock();
        }
        log.trace("Added {} web stubs of {}", stubs.size(), test.getFullName());
    }

    /**
     * Removes the stubs added by the given test node.
     * <p>
     * The node's block is at the tail of each queue: all nested scopes have already been
     * removed. The tail is checked by identity against the node declarations, so a node whose
     * {@code before} did not run cannot remove its parent's stubs.
     *
     * @param test test node that has just finished
     */
    @Override
    public void after(Test test) {
        List<WebStubCall> stubs = test.getWebStubCall();
        if (stubs.isEmpty()) {
            return;
        }
        lock.writeLock().lock();
        try {
            for (WebStubCall stub : stubs) {
                ArrayDeque<RegisteredStub> queue = queue(stub);
                if (queue == null) {
                    continue;
                }
                RegisteredStub last;
                while ((last = queue.peekLast()) != null && containsIdentity(stubs, last.call())) {
                    queue.removeLast();
                }
            }
            byPath.values().removeIf(ArrayDeque::isEmpty);
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Finds the first matching stub. Exact paths are checked before fallback stubs.
     *
     * @param exchange request and its routing context
     * @return matching stub or {@code null}
     */
    public WebStubCall find(WebExchange exchange) {
        lock.readLock().lock();
        try {
            WebStubCall stub = find(exchange, byPath.get(exchange.path()));
            return stub == null ? find(exchange, fallback) : stub;
        } finally {
            lock.readLock().unlock();
        }
    }

    private WebStubCall find(WebExchange exchange, ArrayDeque<RegisteredStub> queue) {
        if (queue == null) {
            return null;
        }
        Iterator<RegisteredStub> iterator = queue.descendingIterator();
        while (iterator.hasNext()) {
            RegisteredStub entry = iterator.next();
            if (matcher.matches(entry.criteria(), exchange)) {
                entry.call().markUsed();
                return entry.call();
            }
        }
        return null;
    }

    private ArrayDeque<RegisteredStub> queue(WebStubCall stub) {
        String path = exactPath(stub);
        return path == null ? fallback : byPath.get(path);
    }

    private void add(RegisteredStub stub) {
        String path = stub.criteria().exactPath();
        if (path == null) {
            fallback.addLast(stub);
            return;
        }
        byPath.computeIfAbsent(path, key -> new ArrayDeque<>()).addLast(stub);
    }

    /**
     * Returns the exact request path of a stub, or {@code null} when the stub belongs to the
     * fallback queue: it has no request, no URL, an empty path or an AntPath pattern.
     */
    private String exactPath(WebStubCall stub) {
        WebStubRequest request = stub.getRequest();
        if (stub.isAnyArgs() || request == null || request.getUrl() == null) {
            return null;
        }
        String path = request.getUrl().getPath();
        if (path == null || path.isEmpty() || PathPattern.isPattern(path)) {
            return null;
        }
        return path;
    }

    private static boolean containsIdentity(List<WebStubCall> stubs, WebStubCall candidate) {
        if (candidate == null) {
            return false;
        }
        for (WebStubCall stub : stubs) {
            if (stub == candidate) {
                return true;
            }
        }
        return false;
    }

    private record RegisteredStub(WebStubCall call, WebStubCriteria criteria) {
    }
}
