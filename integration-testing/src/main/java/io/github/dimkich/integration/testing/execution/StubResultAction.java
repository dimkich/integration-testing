package io.github.dimkich.integration.testing.execution;

import org.mockito.invocation.InvocationOnMock;

/**
 * Action performed by a stub call result instead of returning a configured value.
 */
public interface StubResultAction {
    /**
     * Executes the action for the current stubbed invocation.
     *
     * @param invocation current stubbed invocation
     * @return value returned by the action
     * @throws Throwable any exception thrown by the action
     */
    Object invoke(InvocationOnMock invocation) throws Throwable;
}
