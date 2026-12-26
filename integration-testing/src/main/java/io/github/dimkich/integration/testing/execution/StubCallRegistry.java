package io.github.dimkich.integration.testing.execution;

import io.github.dimkich.integration.testing.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Active registry of regular stub calls.
 * <p>
 * Stub calls are looked up by stub name and method: the outer map leads from stub name to a
 * {@link StubMap} of methods. A test node appends its entries in reverse declaration order when
 * entered and removes them by identity when left. The lookup scans the method list backward,
 * so child tests win over parents and declaration order is preserved inside a node.
 */
public class StubCallRegistry {
    private final Map<String, StubMap<String, StubCall>> stubs = new HashMap<>();

    /**
     * Adds the stub calls of the test node that is being entered.
     *
     * @param test entered test node
     */
    public synchronized void add(Test test) {
        List<StubCall> stubCalls = test.getStubCall();
        for (int i = stubCalls.size() - 1; i >= 0; i--) {
            addLast(stubCalls.get(i));
        }
    }

    /**
     * Removes the stub calls of the test node that is being left.
     *
     * @param test left test node
     */
    public synchronized void remove(Test test) {
        for (StubCall stubCall : test.getStubCall()) {
            remove(stubCall);
        }
    }

    /**
     * Returns the active stub calls of the stub name and method.
     *
     * @param name   stub name
     * @param method stubbed method name
     * @return stub calls in reverse search order, or {@code null}
     */
    public synchronized List<StubCall> get(String name, String method) {
        StubMap<String, StubCall> byMethod = stubs.get(name);
        return byMethod == null ? null : byMethod.get(method);
    }

    /**
     * Appends a dynamically recorded stub call to the active map.
     *
     * @param stubCall recorded stub call
     */
    public synchronized void append(StubCall stubCall) {
        addLast(stubCall);
    }

    /**
     * Removes unused stub calls from the active map.
     *
     * @param test current test node
     */
    public synchronized void removeUnused(Test test) {
        for (StubCall stubCall : List.copyOf(test.getStubCall())) {
            if (!stubCall.isUsed()) {
                remove(stubCall);
            }
        }
    }

    private void addLast(StubCall stubCall) {
        String name = stubCall.getName();
        StubMap<String, StubCall> byMethod = stubs.get(name);
        if (byMethod == null) {
            byMethod = new StubMap<>();
            stubs.put(name, byMethod);
        }
        byMethod.addLast(stubCall.getMethod(), stubCall);
    }

    private void remove(StubCall stubCall) {
        String name = stubCall.getName();
        StubMap<String, StubCall> byMethod = stubs.get(name);
        if (byMethod == null) {
            return;
        }
        byMethod.remove(stubCall.getMethod(), stubCall);
        if (byMethod.isEmpty()) {
            stubs.remove(name);
        }
    }
}
