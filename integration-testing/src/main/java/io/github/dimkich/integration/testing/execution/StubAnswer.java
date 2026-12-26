
package io.github.dimkich.integration.testing.execution;

import eu.ciechanowiec.sneakyfun.SneakyRunnable;
import eu.ciechanowiec.sneakyfun.SneakySupplier;
import io.github.sugarcubes.cloner.Cloner;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.mockito.Answers;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mockito {@link Answer} implementation used by integration-testing to intercept method invocations,
 * record {@link StubCall} metadata and optionally call real methods or return stubbed results.
 * <p>
 * Interception is globally controlled by the static {@link #enabled} flag which is switched on only
 * within the {@link #enable(SneakySupplier)} and {@link #enable(SneakyRunnable)} scopes.
 * Outside of these scopes the answer delegates directly to {@link InvocationOnMock#callRealMethod()}.
 */
@RequiredArgsConstructor
public class StubAnswer implements Answer<Object> {
    /**
     * Global flag that enables interception when {@code true}.
     * It is managed only by {@link #enable(SneakySupplier)} and {@link #enable(SneakyRunnable)}.
     */
    @Getter
    private static volatile boolean enabled = false;

    private final String name;
    private final Set<String> methods;
    private final StubProperties properties;
    private final TestExecutor testExecutor;
    private final Cloner cloner;
    private final boolean isSpy;
    private final boolean cloneArgsAndResult;

    /**
     * Threads that are currently executing a real method or a result action of this stub.
     * A call made by such a thread is internal and is not recorded.
     */
    private final Set<Thread> realCallThreads = ConcurrentHashMap.newKeySet();

    /**
     * Executes the supplied code with interception globally enabled.
     * <p>
     * The {@link #enabled} flag is always reset back to {@code false} after execution.
     *
     * @param supplier code to execute while interception is enabled
     * @param <T>      result type
     * @param <E>      checked exception type that the supplier may throw
     * @return value returned by the supplied code
     * @throws E any exception thrown by the supplier
     */
    public static <T, E extends Exception> T enable(SneakySupplier<T, E> supplier) throws E {
        enabled = true;
        try {
            return supplier.get();
        } finally {
            enabled = false;
        }
    }

    /**
     * Executes the given runnable with interception globally enabled.
     * <p>
     * The {@link #enabled} flag is always reset back to {@code false} after execution.
     *
     * @param runnable code to execute while interception is enabled
     * @param <E>      checked exception type that the runnable may throw
     * @throws E any exception thrown by the runnable
     */
    public static <E extends Exception> void enable(SneakyRunnable<E> runnable) throws E {
        enabled = true;
        try {
            runnable.run();
        } finally {
            enabled = false;
        }
    }

    /**
     * Handles a Mockito invocation, optionally delegating to the real method and/or storing
     * invocation data in {@link StubCall} instances according to {@link StubProperties}.
     *
     * @param invocation current stubbed invocation
     * @return value to be returned from the stubbed method
     * @throws Throwable any error thrown by the real method
     */
    @Override
    public Object answer(InvocationOnMock invocation) throws Throwable {
        if (!enabled || methods != null && !methods.contains(invocation.getMethod().getName())) {
            return invocation.callRealMethod();
        }
        List<Object> args = Arrays.stream(invocation.getArguments()).toList();
        args = args.isEmpty() ? null : args;
        StubCall stubCall = testExecutor.search(name, invocation.getMethod().getName(), args);
        if (stubCall != null && stubCall.isDisabled()) {
            return invocation.callRealMethod();
        }

        boolean stubCallFound = stubCall != null;
        if (stubCall == null) {
            stubCall = new StubCall().setName(name);
            stubCall.setMethod(invocation.getMethod().getName());
            stubCall.setUsed(true);
            stubCall.setArgs(args);
        }
        if (addStubCall(stubCallFound)) {
            if (cloneArgsAndResult && stubCall.getArgs() != null) {
                stubCall.setArgs(stubCall.getArgs().stream().map(cloner::clone).toList());
            }
            testExecutor.addStubCall(stubCall);
        }
        int callIndex = stubCall.nextCallIndex();
        if (stubCallFound) {
            stubCall.applyArgChanges(callIndex, args);
        }
        if (callRealMethod(stubCallFound)) {
            boolean added = enterRealCall();
            try {
                Object result = invocation.callRealMethod();
                stubCall.addResult(result);
            } catch (Throwable e) {
                stubCall.addResult(e);
            } finally {
                exitRealCall(added);
            }
        }
        if (returnMock(stubCallFound)) {
            if (invocation.getMethod().getReturnType().equals(Void.TYPE)) {
                return null;
            }
            stubCall.addResult(Mockito.mock(invocation.getMethod().getReturnType(), Mockito.withSettings()
                    .defaultAnswer(Answers.RETURNS_DEEP_STUBS).stubOnly()));
        }
        Object result = stubCall.getResultAtOrThrow(callIndex);
        if (result instanceof StubResultAction action) {
            boolean added = enterRealCall();
            try {
                Object actionResult = action.invoke(invocation);
                return cloneArgsAndResult ? cloner.clone(actionResult) : actionResult;
            } finally {
                exitRealCall(added);
            }
        }
        return cloneArgsAndResult ? cloner.clone(result) : result;
    }

    private boolean callRealMethod(boolean stubCallFound) {
        return (isSpy && !stubCallFound) || properties.isAlwaysCallRealMethods()
                || properties.isCallRealMethodsOnNoData() && !stubCallFound;
    }

    private boolean enterRealCall() {
        return realCallThreads.add(Thread.currentThread());
    }

    private void exitRealCall(boolean added) {
        if (added) {
            realCallThreads.remove(Thread.currentThread());
        }
    }

    private boolean addStubCall(boolean stubCallFound) {
        return !realCallThreads.contains(Thread.currentThread())
                && (!stubCallFound || properties.isAlwaysCallRealMethods())
                && (!isSpy || properties.isSpyCreateData());
    }

    private boolean returnMock(boolean stubCallFound) {
        if (stubCallFound) {
            return false;
        }
        return properties.isReturnMockOnNoData() && !callRealMethod(false);
    }
}
