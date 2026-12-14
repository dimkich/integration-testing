package io.github.dimkich.integration.testing.execution;

import lombok.Data;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * {@link Answer} implementation that delegates calls to a wrapped {@link Answer}
 * while allowing real method invocations on the original object instance that
 * corresponds to a given stub instance.
 * <p>
 * The mapping between stub instances and the corresponding original objects is
 * stored in a {@link WeakHashMap} to avoid memory leaks.
 */
@Data
public class StubConstructionAnswer implements Answer<Object> {
    private final Answer<Object> answer;
    private final Map<Object, Object> mockToObject = new WeakHashMap<>();

    @Override
    public Object answer(InvocationOnMock invocation) throws Throwable {
        return answer.answer(new InvocationOnMock() {
            @Override
            public Object getMock() {
                return invocation.getMock();
            }

            @Override
            public Method getMethod() {
                return invocation.getMethod();
            }

            @Override
            public Object[] getRawArguments() {
                return invocation.getRawArguments();
            }

            @Override
            public Object[] getArguments() {
                return invocation.getArguments();
            }

            @Override
            public <T> T getArgument(int index) {
                return invocation.getArgument(index);
            }

            @Override
            public <T> T getArgument(int index, Class<T> clazz) {
                return invocation.getArgument(index, clazz);
            }

            @Override
            public Object callRealMethod() throws Throwable {
                try {
                    return invocation.getMethod().invoke(mockToObject.get(invocation.getMock()),
                            invocation.getRawArguments());
                } catch (InvocationTargetException e) {
                    throw e.getTargetException();
                }
            }
        });
    }
}
