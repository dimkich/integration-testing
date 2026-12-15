package io.github.dimkich.integration.testing.execution;

import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.mockito.invocation.InvocationOnMock;

/**
 * Stub call result that calls the real method instead of returning a configured value.
 * <p>
 * The result of the real method is not recorded into the stub call, and its exception is
 * propagated unchanged.
 */
@EqualsAndHashCode
@ToString
public class CallRealMethod implements StubResultAction {
    /**
     * The canonical marker instance used by the framework.
     */
    public static final CallRealMethod INSTANCE = new CallRealMethod();

    @Override
    public Object invoke(InvocationOnMock invocation) throws Throwable {
        return invocation.callRealMethod();
    }
}
